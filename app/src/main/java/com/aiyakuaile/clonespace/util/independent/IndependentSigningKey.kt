package com.aiyakuaile.clonespace.util.independent

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.android.apksig.ApkSigner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPrivateKey
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Calendar
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Dedicated signing identity for independent copies. Every independent copy
 * (all spaces, all originals) shares this one identity, so updates of an
 * independent copy verify against the previous install.
 *
 * Key storage (P2): the RSA key pair is a *software* key so it can be
 * backed up. At rest it lives in the app-private files dir, AES-256-GCM
 * encrypted under a wrapping key that never leaves AndroidKeyStore; the
 * plaintext only exists in memory while signing/exporting. Losing both the
 * app data and the backup means existing independent copies can no longer
 * be updated in place and must be uninstalled first.
 *
 * P1 generated the key inside AndroidKeyStore, which is non-exportable by
 * design. Such a legacy key is still used for signing while it is the only
 * key (existing P1 copies keep updating), but it can never be backed up:
 * [keyState] reports [KeyState.LEGACY_NON_EXPORTABLE] and the settings UI
 * offers an explicit switch to a new exportable key, after which copies
 * signed by the legacy key must be uninstalled and reinstalled once.
 *
 * Backup file format v1 (all integers big-endian):
 * `magic "CSIKB1" | salt(16) | iv(12) | pbkdf2Iterations(int32) |
 *  AES-256-GCM ciphertext`, key = PBKDF2-HmacSHA256(password, salt,
 * 310k iterations), header bytes as GCM AAD. Plaintext is the serialized
 * key material (see [serializeKeyMaterial]). Anyone holding the file plus
 * its password can sign updates that installed independent copies accept,
 * so the UI treats export as handing out the identity itself.
 */
object IndependentSigningKey {

    private const val SIGNER_NAME = "CLONESPACE"

    /** P1 AndroidKeyStore alias; non-exportable, kept for compatibility. */
    private const val LEGACY_KEY_ALIAS = "clonespace_independent_signing"

    /** AndroidKeyStore AES key wrapping the software signing key at rest. */
    private const val WRAP_KEY_ALIAS = "clonespace_independent_wrap"
    private const val KEY_DIR = "independent"
    private const val KEY_FILE = "signing_key.wrapped"

    private val WRAPPED_MAGIC = "CSIKW1".toByteArray(Charsets.US_ASCII)
    private val BACKUP_MAGIC = "CSIKB1".toByteArray(Charsets.US_ASCII)
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val SALT_BYTES = 16
    private const val PBKDF2_ITERATIONS = 310_000
    private const val MIN_BACKUP_PASSWORD_LENGTH = 8
    private const val MAX_BACKUP_BYTES = 1024 * 1024

    private val lock = Any()

    enum class KeyState {
        /** No key yet; the first independent install/export generates one. */
        NONE,

        /** Only the P1 AndroidKeyStore key exists; cannot be backed up. */
        LEGACY_NON_EXPORTABLE,

        /** Software key present; export/import available. */
        EXPORTABLE
    }

    /** Parsed, validated backup contents; private key stays in memory only. */
    class ParsedBackup internal constructor(
        val privateKey: PrivateKey,
        val certificate: X509Certificate
    )

    /** Signs [unsignedApk] into [signedApk] with APK Signature Scheme v2+v3. */
    fun sign(ctx: Context, unsignedApk: File, signedApk: File) {
        val (privateKey, certificate) = keyAndCertificate(ctx)
        val signerConfig = ApkSigner.SignerConfig.Builder(
            SIGNER_NAME, privateKey, listOf(certificate)
        ).build()
        ApkSigner.Builder(listOf(signerConfig))
            .setInputApk(unsignedApk)
            .setOutputApk(signedApk)
            // Independent copies only ever install on this device
            // (minSdk 33), so v1/JAR signing is unnecessary weight.
            .setV1SigningEnabled(false)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .setMinSdkVersion(24)
            .build()
            .sign()
    }

    fun keyState(ctx: Context): KeyState = synchronized(lock) {
        when {
            keyFile(ctx).isFile -> KeyState.EXPORTABLE
            legacyEntry() != null -> KeyState.LEGACY_NON_EXPORTABLE
            else -> KeyState.NONE
        }
    }

    /**
     * The existing signing certificate without generating a key, or null if
     * no key has been created yet (fresh install or cleared app data).
     * Throws if a stored software key exists but cannot be unwrapped: that
     * state must surface, never silently mint a replacement identity.
     */
    fun existingCertificate(ctx: Context): X509Certificate? = synchronized(lock) {
        if (keyFile(ctx).isFile) {
            loadSoftwareKey(ctx).second
        } else {
            legacyEntry()?.certificate as? X509Certificate
        }
    }

    /** SHA-256 fingerprint, colon-separated uppercase hex. */
    fun fingerprint(certificate: X509Certificate): String =
        MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
            .joinToString(":") { "%02X".format(it) }

    /**
     * Generates the exportable software key, shadowing any legacy key.
     * Existing copies signed by the legacy key will need one
     * uninstall/reinstall; the caller confirms that with the user first.
     * No-op (returns current certificate) if a software key already exists.
     */
    fun switchToExportableKey(ctx: Context): X509Certificate = synchronized(lock) {
        if (keyFile(ctx).isFile) return@synchronized loadSoftwareKey(ctx).second
        val generated = generateSoftwareKey()
        storeSoftwareKey(ctx, generated.first, generated.second)
        generated.second
    }

    /**
     * Writes a password-encrypted backup of the signing key to [out].
     * Generates the software key first if none exists. Refuses while only
     * the legacy non-exportable key exists; switch explicitly beforehand.
     */
    fun exportBackup(ctx: Context, password: CharArray, out: OutputStream) {
        require(password.size >= MIN_BACKUP_PASSWORD_LENGTH) {
            "backup password must be at least $MIN_BACKUP_PASSWORD_LENGTH characters"
        }
        // Whole export under the lock: an import landing mid-export must
        // not produce a backup of a no-longer-current identity.
        synchronized(lock) {
            val (privateKey, certificate) = when {
                keyFile(ctx).isFile -> loadSoftwareKey(ctx)
                legacyEntry() != null -> throw IllegalStateException(
                    "legacy AndroidKeyStore key cannot be exported"
                )
                else -> generateSoftwareKey().also {
                    storeSoftwareKey(ctx, it.first, it.second)
                }
            }
            val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
            val iv = ByteArray(GCM_IV_BYTES).also { SecureRandom().nextBytes(it) }
            val header = ByteArrayOutputStream().apply {
                write(BACKUP_MAGIC)
                write(salt)
                write(iv)
                DataOutputStream(this).writeInt(PBKDF2_ITERATIONS)
            }.toByteArray()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.ENCRYPT_MODE,
                deriveBackupKey(password, salt, PBKDF2_ITERATIONS),
                GCMParameterSpec(GCM_TAG_BITS, iv)
            )
            cipher.updateAAD(header)
            val ciphertext =
                cipher.doFinal(serializeKeyMaterial(privateKey, certificate))
            out.write(header)
            out.write(ciphertext)
            out.flush()
        }
    }

    /**
     * Decrypts and validates a backup without applying it, so the UI can
     * show the fingerprint and impact before the user confirms the switch.
     * Throws [IllegalArgumentException] for a wrong password or a file that
     * is not a valid CloneSpace key backup.
     */
    fun parseBackup(password: CharArray, input: InputStream): ParsedBackup {
        // Bounded read: a picked file is untrusted input, never slurp it whole.
        val bytes = ByteArrayOutputStream().use { buffer ->
            val chunk = ByteArray(8192)
            while (true) {
                val read = input.read(chunk)
                if (read < 0) break
                buffer.write(chunk, 0, read)
                require(buffer.size() <= MAX_BACKUP_BYTES) {
                    "backup file size out of range"
                }
            }
            buffer.toByteArray()
        }
        require(bytes.isNotEmpty()) { "backup file is empty" }
        val headerSize = BACKUP_MAGIC.size + SALT_BYTES + GCM_IV_BYTES + 4
        require(bytes.size > headerSize + GCM_TAG_BITS / 8) { "backup file too small" }
        require(bytes.copyOfRange(0, BACKUP_MAGIC.size).contentEquals(BACKUP_MAGIC)) {
            "not a CloneSpace independent-key backup"
        }
        val salt = bytes.copyOfRange(BACKUP_MAGIC.size, BACKUP_MAGIC.size + SALT_BYTES)
        val iv = bytes.copyOfRange(
            BACKUP_MAGIC.size + SALT_BYTES,
            BACKUP_MAGIC.size + SALT_BYTES + GCM_IV_BYTES
        )
        val iterations = DataInputStream(
            ByteArrayInputStream(bytes, headerSize - 4, 4)
        ).readInt()
        // Bound the work a hostile/corrupt file can make us do.
        require(iterations in 10_000..2_000_000) { "backup KDF parameters out of range" }
        val plaintext = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                deriveBackupKey(password, salt, iterations),
                GCMParameterSpec(GCM_TAG_BITS, iv)
            )
            cipher.updateAAD(bytes.copyOfRange(0, headerSize))
            cipher.doFinal(bytes, headerSize, bytes.size - headerSize)
        } catch (e: Exception) {
            throw IllegalArgumentException("wrong password or corrupted backup", e)
        }
        val (privateKey, certificate) = try {
            deserializeKeyMaterial(plaintext)
        } catch (e: Exception) {
            throw IllegalArgumentException("backup key material is invalid", e)
        }
        validateKeyMaterial(privateKey, certificate)
        return ParsedBackup(privateKey, certificate)
    }

    /**
     * Replaces the current signing identity with [backup]. Copies signed by
     * the previous identity can no longer be updated in place afterwards;
     * the caller confirms that impact with the user first.
     */
    fun applyBackup(ctx: Context, backup: ParsedBackup) {
        synchronized(lock) {
            storeSoftwareKey(ctx, backup.privateKey, backup.certificate)
        }
    }

    // ---- identity resolution ----

    private fun keyAndCertificate(ctx: Context): Pair<PrivateKey, X509Certificate> =
        synchronized(lock) {
            when {
                keyFile(ctx).isFile -> loadSoftwareKey(ctx)
                else -> {
                    val legacy = legacyEntry()
                    val legacyCert = legacy?.certificate as? X509Certificate
                    if (legacy != null && legacyCert != null) {
                        legacy.privateKey to legacyCert
                    } else {
                        generateSoftwareKey().also {
                            storeSoftwareKey(ctx, it.first, it.second)
                        }
                    }
                }
            }
        }

    private fun legacyEntry(): KeyStore.PrivateKeyEntry? {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return keyStore.getEntry(LEGACY_KEY_ALIAS, null) as? KeyStore.PrivateKeyEntry
    }

    private fun generateSoftwareKey(): Pair<PrivateKey, X509Certificate> {
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA)
        generator.initialize(2048)
        val keyPair = generator.generateKeyPair()
        val now = Calendar.getInstance()
        val start = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        val end = (now.clone() as Calendar).apply { add(Calendar.YEAR, 30) }
        val certificate = SelfSignedCertificate.generate(
            keyPair,
            commonName = "CloneSpace Independent",
            organization = "CloneSpace",
            notBefore = start.time,
            notAfter = end.time
        )
        return keyPair.private to certificate
    }

    // ---- wrapped at-rest storage ----

    private fun keyFile(ctx: Context): File =
        File(File(ctx.applicationContext.filesDir, KEY_DIR), KEY_FILE)

    private fun loadSoftwareKey(ctx: Context): Pair<PrivateKey, X509Certificate> {
        val bytes = keyFile(ctx).readBytes()
        val headerSize = WRAPPED_MAGIC.size + GCM_IV_BYTES
        check(bytes.size > headerSize && bytes.copyOfRange(0, WRAPPED_MAGIC.size)
            .contentEquals(WRAPPED_MAGIC)) {
            "stored independent signing key is corrupted"
        }
        val iv = bytes.copyOfRange(WRAPPED_MAGIC.size, headerSize)
        val plaintext = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE, wrappingKey(createIfMissing = false),
                GCMParameterSpec(GCM_TAG_BITS, iv)
            )
            cipher.updateAAD(WRAPPED_MAGIC)
            cipher.doFinal(bytes, headerSize, bytes.size - headerSize)
        } catch (e: Exception) {
            throw IllegalStateException(
                "stored independent signing key cannot be decrypted " +
                    "(wrapping key lost or file corrupted)", e
            )
        }
        return deserializeKeyMaterial(plaintext)
    }

    private fun storeSoftwareKey(
        ctx: Context,
        privateKey: PrivateKey,
        certificate: X509Certificate
    ) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        // AndroidKeyStore GCM keys require randomized encryption by
        // default: the cipher generates the IV, we just persist it.
        cipher.init(Cipher.ENCRYPT_MODE, wrappingKey(createIfMissing = true))
        val iv = cipher.iv
        cipher.updateAAD(WRAPPED_MAGIC)
        val ciphertext = cipher.doFinal(serializeKeyMaterial(privateKey, certificate))

        val target = keyFile(ctx)
        target.parentFile?.mkdirs()
        // Write-then-rename so a crash mid-write cannot destroy the only
        // copy of the identity.
        val temp = File(target.parentFile, "$KEY_FILE.tmp")
        temp.outputStream().use { out ->
            out.write(WRAPPED_MAGIC)
            out.write(iv)
            out.write(ciphertext)
        }
        if (!temp.renameTo(target)) {
            temp.delete()
            throw IllegalStateException("cannot store independent signing key")
        }
    }

    private fun wrappingKey(createIfMissing: Boolean): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(WRAP_KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)
            ?.let { return it.secretKey }
        check(createIfMissing) { "independent key wrapping key is missing" }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore"
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                WRAP_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return generator.generateKey()
    }

    // ---- key material serialization / backup crypto ----

    /**
     * `version(1) | pkcs8Length(int32) | pkcs8 | certLength(int32) | certDer`.
     * Shared by the wrapped file and the backup plaintext.
     */
    private fun serializeKeyMaterial(
        privateKey: PrivateKey,
        certificate: X509Certificate
    ): ByteArray {
        val pkcs8 = privateKey.encoded
            ?: throw IllegalStateException("signing key is not exportable")
        val certDer = certificate.encoded
        val out = ByteArrayOutputStream(1 + 4 + pkcs8.size + 4 + certDer.size)
        val data = DataOutputStream(out)
        data.writeByte(1)
        data.writeInt(pkcs8.size)
        data.write(pkcs8)
        data.writeInt(certDer.size)
        data.write(certDer)
        data.flush()
        return out.toByteArray()
    }

    private fun deserializeKeyMaterial(
        bytes: ByteArray
    ): Pair<PrivateKey, X509Certificate> {
        val data = DataInputStream(ByteArrayInputStream(bytes))
        require(data.readByte().toInt() == 1) { "unsupported key material version" }
        val pkcs8 = ByteArray(data.readInt().also {
            require(it in 1..(64 * 1024)) { "private key size out of range" }
        }).also { data.readFully(it) }
        val certDer = ByteArray(data.readInt().also {
            require(it in 1..(64 * 1024)) { "certificate size out of range" }
        }).also { data.readFully(it) }
        require(data.available() == 0) { "trailing bytes in key material" }
        val privateKey = KeyFactory.getInstance(KeyProperties.KEY_ALGORITHM_RSA)
            .generatePrivate(PKCS8EncodedKeySpec(pkcs8))
        val certificate = CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(certDer)) as X509Certificate
        return privateKey to certificate
    }

    /**
     * An imported identity must be usable for signing updates: RSA >= 2048,
     * certificate currently valid, and private key actually matching the
     * certificate (proven by a sign/verify round trip).
     */
    private fun validateKeyMaterial(
        privateKey: PrivateKey,
        certificate: X509Certificate
    ) {
        val rsa = privateKey as? RSAPrivateKey
            ?: throw IllegalArgumentException("backup key is not RSA")
        require(rsa.modulus.bitLength() >= 2048) {
            "backup RSA key is smaller than 2048 bits"
        }
        try {
            certificate.checkValidity()
        } catch (e: Exception) {
            throw IllegalArgumentException("backup certificate is not currently valid", e)
        }
        val challenge = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(privateKey)
        signer.update(challenge)
        val signature = signer.sign()
        val verifier = Signature.getInstance("SHA256withRSA")
        verifier.initVerify(certificate.publicKey)
        verifier.update(challenge)
        require(verifier.verify(signature)) {
            "backup private key does not match its certificate"
        }
    }

    private fun deriveBackupKey(
        password: CharArray,
        salt: ByteArray,
        iterations: Int
    ): SecretKey {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            val encoded = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
            return SecretKeySpec(encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
