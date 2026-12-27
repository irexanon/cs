package com.onebitmonochrome.blacksbbox.util

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import com.onebitmonochrome.blacksbbox.data.CloneStore
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Ported from Silo encrypted backup system:
 * - AES-256-GCM with PBKDF2WithHmacSHA256 (120,000 rounds, random salt & IV)
 * - Password strength meter (Weak / Fair / Good / Strong)
 * - Global SAF backup folder tree URI
 * - Auto-backup schedule preference (Off / Daily / Weekly)
 */
object EncryptedBackupManager {
    private const val PREFS = "swiftspace_encrypted_backup"
    private const val KEY_TREE_URI = "saf_backup_tree_uri"
    private const val KEY_SCHEDULE_DAYS = "auto_backup_schedule_days"
    private const val KEY_LAST_AUTO_BACKUP = "last_auto_backup_ms"

    private const val MAGIC = "SSBK1"
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val PBKDF2_ITERS = 120_000

    enum class PasswordStrength(val score: Int, val label: String) {
        WEAK(1, "Weak"),
        FAIR(2, "Fair"),
        GOOD(3, "Good"),
        STRONG(4, "Strong")
    }

    data class EncryptedRestoreSummary(
        val favoritesAdded: Int,
        val badgesRestored: Int,
        val labelsRestored: Int,
        val exportedAt: Long
    )

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun evaluatePassword(password: String): PasswordStrength {
        if (password.length < 6) return PasswordStrength.WEAK
        var points = 0
        if (password.length >= 8) points++
        if (password.length >= 12) points++
        if (password.any { it.isLowerCase() } && password.any { it.isUpperCase() }) points++
        if (password.any { it.isDigit() }) points++
        if (password.any { !it.isLetterOrDigit() }) points++
        return when {
            points >= 4 -> PasswordStrength.STRONG
            points == 3 -> PasswordStrength.GOOD
            points == 2 -> PasswordStrength.FAIR
            else -> PasswordStrength.WEAK
        }
    }

    fun getBackupFolderUri(context: Context): Uri? {
        val raw = prefs(context).getString(KEY_TREE_URI, null) ?: return null
        return runCatching { Uri.parse(raw) }.getOrNull()
    }

    fun setBackupFolderUri(context: Context, uri: Uri?) {
        if (uri == null) {
            prefs(context).edit().remove(KEY_TREE_URI).apply()
            return
        }
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }
        prefs(context).edit().putString(KEY_TREE_URI, uri.toString()).apply()
    }

    fun getBackupFolderLabel(context: Context): String {
        val uri = getBackupFolderUri(context) ?: return ""
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(uri)
            val tail = docId.substringAfter(':').substringAfterLast('/')
            tail.ifBlank { docId }
        }.getOrDefault(uri.lastPathSegment.orEmpty())
    }

    /** Copies a file into the configured global SAF backup folder using built-in DocumentsContract. */
    fun mirrorFileToGlobalFolder(context: Context, fileName: String, mimeType: String, bytes: ByteArray): Boolean {
        val treeUri = getBackupFolderUri(context) ?: return false
        return runCatching {
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            val targetUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                mimeType,
                fileName
            ) ?: return false
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                out.write(bytes)
            } ?: return false
            true
        }.getOrDefault(false)
    }

    fun getScheduleDays(context: Context): Int = prefs(context).getInt(KEY_SCHEDULE_DAYS, 0)

    fun setScheduleDays(context: Context, days: Int) {
        prefs(context).edit().putInt(KEY_SCHEDULE_DAYS, days).apply()
    }

    fun getLastAutoBackupAt(context: Context): Long = prefs(context).getLong(KEY_LAST_AUTO_BACKUP, 0L)

    fun markAutoBackupDone(context: Context) {
        prefs(context).edit().putLong(KEY_LAST_AUTO_BACKUP, System.currentTimeMillis()).apply()
    }

    fun isAutoBackupDue(context: Context): Boolean {
        val days = getScheduleDays(context)
        if (days <= 0) return false
        val last = getLastAutoBackupAt(context)
        val intervalMs = days * 24L * 60 * 60 * 1000
        return System.currentTimeMillis() - last >= intervalMs
    }

    fun suggestedFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "swiftspace_encrypted_$stamp.ssbk"
    }

    fun exportEncryptedToUri(context: Context, uri: Uri, password: String): Boolean {
        if (password.length < 4) return false
        return runCatching {
            val payload = buildPayloadJson(context).toString().toByteArray(StandardCharsets.UTF_8)
            val blob = encryptBytes(payload, password)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(blob)
            } ?: return false
            markAutoBackupDone(context)
            true
        }.getOrDefault(false)
    }

    fun importEncryptedFromUri(context: Context, uri: Uri, password: String): EncryptedRestoreSummary? {
        if (password.isEmpty()) return null
        return runCatching {
            val blob = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val plain = decryptBytes(blob, password) ?: return null
            val root = JSONObject(String(plain, StandardCharsets.UTF_8))
            val favAdded = root.optJSONArray("locationFavorites")?.let {
                LocationFavoritesStore.mergeFromJsonArray(context, it)
            } ?: 0
            root.optJSONObject("locationMotion")?.let {
                LocationMotionPrefs.importJson(it, context)
            }
            val badgesRestored = root.optJSONObject("cloneBadges")?.let {
                CloneCustomization.importBadgesJson(context, it)
            } ?: 0
            var labelsRestored = 0
            val labels = root.optJSONObject("cloneLabels")
            if (labels != null) {
                val keys = labels.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val name = labels.optString(key).trim()
                    if (name.isNotEmpty() && CloneStore.clone(key) != null) {
                        CloneStore.renameClone(key, name)
                        labelsRestored++
                    }
                }
            }
            root.optJSONObject("isolation")?.let { iso ->
                IsolationPolicyStore.setStrictIsolation(context, iso.optBoolean("strict", true))
                IsolationPolicyStore.setClipboardGuardEnabled(context, iso.optBoolean("clipboardGuard", false))
                IsolationPolicyStore.setPermissionWatcherEnabled(context, iso.optBoolean("permWatcher", true))
            }
            EncryptedRestoreSummary(
                favoritesAdded = favAdded,
                badgesRestored = badgesRestored,
                labelsRestored = labelsRestored,
                exportedAt = root.optLong("exportedAt", 0L)
            )
        }.getOrNull()
    }

    private fun buildPayloadJson(context: Context): JSONObject = JSONObject().apply {
        put("formatVersion", 2)
        put("app", "SwiftSpace")
        put("exportedAt", System.currentTimeMillis())
        put("locationFavorites", LocationFavoritesStore.toJsonArray(context))
        put("locationMotion", LocationMotionPrefs.exportJson(context))
        put("cloneBadges", CloneCustomization.exportBadgesJson(context))
        val labels = JSONObject()
        CloneStore.groups().flatMap { CloneStore.groupClones(it.id) }.forEach { clone ->
            if (!clone.label.isNullOrBlank()) labels.put(clone.key, clone.label)
        }
        put("cloneLabels", labels)
        put("isolation", JSONObject().apply {
            put("strict", IsolationPolicyStore.isStrictIsolation(context))
            put("clipboardGuard", IsolationPolicyStore.isClipboardGuardEnabled(context))
            put("permWatcher", IsolationPolicyStore.isPermissionWatcherEnabled(context))
        })
    }

    private fun encryptBytes(plain: ByteArray, password: String): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plain)
        val magicBytes = MAGIC.toByteArray(StandardCharsets.US_ASCII)
        val out = ByteArrayOutputStream(magicBytes.size + salt.size + iv.size + cipherBytes.size)
        out.write(magicBytes)
        out.write(salt)
        out.write(iv)
        out.write(cipherBytes)
        return out.toByteArray()
    }

    private fun decryptBytes(blob: ByteArray, password: String): ByteArray? {
        val magicBytes = MAGIC.toByteArray(StandardCharsets.US_ASCII)
        val minLen = magicBytes.size + SALT_BYTES + IV_BYTES + 16
        if (blob.size < minLen) return null
        val header = String(blob, 0, magicBytes.size, StandardCharsets.US_ASCII)
        if (header != MAGIC) return null
        val buf = ByteBuffer.wrap(blob, magicBytes.size, blob.size - magicBytes.size)
        val salt = ByteArray(SALT_BYTES)
        val iv = ByteArray(IV_BYTES)
        buf.get(salt)
        buf.get(iv)
        val cipherBytes = ByteArray(buf.remaining())
        buf.get(cipherBytes)
        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(cipherBytes)
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val raw = factory.generateSecret(spec).encoded
        return SecretKeySpec(raw, "AES")
    }
}
