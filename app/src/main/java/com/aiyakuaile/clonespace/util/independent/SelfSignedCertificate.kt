package com.aiyakuaile.clonespace.util.independent

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.KeyPair
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Minimal X.509 v3 self-signed certificate generation (SHA256withRSA) with
 * a hand-rolled DER encoder.
 *
 * Why hand-rolled: the independent signing key must be exportable for
 * backup, so it is a software key (see [IndependentSigningKey]); JCA can
 * parse certificates but cannot create them, AndroidKeyStore certificates
 * only exist for non-exportable keys, and the app carries no BouncyCastle
 * dependency for this one job. The encoding is the smallest correct subset:
 * CN/O subject, BasicConstraints CA:false, KeyUsage digitalSignature.
 *
 * The result is parsed back through [CertificateFactory] and verified
 * against the public key before returning, so an encoding bug fails here
 * instead of producing an uninstallable package later.
 */
internal object SelfSignedCertificate {

    // sha256WithRSAEncryption (PKCS#1)
    private val OID_SHA256_WITH_RSA = oid(1, 2, 840, 113549, 1, 1, 11)
    private val OID_CN = oid(2, 5, 4, 3)
    private val OID_O = oid(2, 5, 4, 10)
    private val OID_BASIC_CONSTRAINTS = oid(2, 5, 29, 19)
    private val OID_KEY_USAGE = oid(2, 5, 29, 15)

    fun generate(
        keyPair: KeyPair,
        commonName: String,
        organization: String,
        notBefore: Date,
        notAfter: Date
    ): X509Certificate {
        val algorithmId = sequence(OID_SHA256_WITH_RSA, nullValue())
        val name = distinguishedName(commonName, organization)
        val tbs = sequence(
            // [0] EXPLICIT version v3 (2)
            explicit(0, integer(byteArrayOf(2))),
            integer(serialNumber()),
            algorithmId,
            name, // issuer
            sequence(time(notBefore), time(notAfter)),
            name, // subject
            // SubjectPublicKeyInfo is already DER from JCA.
            keyPair.public.encoded,
            // [3] EXPLICIT extensions
            explicit(
                3,
                sequence(
                    extension(OID_BASIC_CONSTRAINTS, critical = true, sequence()),
                    extension(
                        OID_KEY_USAGE,
                        critical = true,
                        // BIT STRING: digitalSignature (bit 0), 7 unused bits.
                        tlv(0x03, byteArrayOf(7, 0x80.toByte()))
                    )
                )
            )
        )

        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(keyPair.private)
        signer.update(tbs)
        val signature = signer.sign()

        val der = sequence(
            tbs,
            algorithmId,
            // BIT STRING with 0 unused bits.
            tlv(0x03, byteArrayOf(0) + signature)
        )
        val certificate = CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(der)) as X509Certificate
        certificate.verify(keyPair.public)
        certificate.checkValidity()
        return certificate
    }

    private fun distinguishedName(commonName: String, organization: String): ByteArray =
        sequence(
            rdn(OID_CN, commonName),
            rdn(OID_O, organization)
        )

    private fun rdn(oid: ByteArray, value: String): ByteArray =
        tlv(0x31, sequence(oid, tlv(0x0C, value.toByteArray(Charsets.UTF_8))))

    private fun extension(oid: ByteArray, critical: Boolean, value: ByteArray): ByteArray =
        if (critical) {
            sequence(oid, tlv(0x01, byteArrayOf(0xFF.toByte())), tlv(0x04, value))
        } else {
            sequence(oid, tlv(0x04, value))
        }

    /** Positive 63-bit serial; zero is not a valid serial here. */
    private fun serialNumber(): ByteArray {
        val bytes = ByteArray(8)
        do {
            SecureRandom().nextBytes(bytes)
            bytes[0] = (bytes[0].toInt() and 0x7F).toByte()
        } while (bytes.all { it == 0.toByte() })
        return bytes
    }

    /**
     * UTCTime through 2049, GeneralizedTime from 2050 (RFC 5280 §4.1.2.5).
     * Certificates live 30 years, so the far date always needs the latter.
     */
    private fun time(date: Date): ByteArray {
        val utc = TimeZone.getTimeZone("UTC")
        val year = SimpleDateFormat("yyyy", Locale.US)
            .apply { timeZone = utc }.format(date).toInt()
        return if (year < 2050) {
            val format = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US)
                .apply { timeZone = utc }
            tlv(0x17, format.format(date).toByteArray(Charsets.US_ASCII))
        } else {
            val format = SimpleDateFormat("yyyyMMddHHmmss'Z'", Locale.US)
                .apply { timeZone = utc }
            tlv(0x18, format.format(date).toByteArray(Charsets.US_ASCII))
        }
    }

    // ---- DER primitives ----

    private fun sequence(vararg parts: ByteArray): ByteArray =
        tlv(0x30, concat(parts))

    private fun explicit(tag: Int, content: ByteArray): ByteArray =
        tlv(0xA0 or tag, content)

    private fun integer(bytes: ByteArray): ByteArray = tlv(0x02, bytes)

    private fun nullValue(): ByteArray = byteArrayOf(0x05, 0x00)

    private fun oid(vararg arcs: Int): ByteArray {
        val body = ByteArrayOutputStream()
        body.write(arcs[0] * 40 + arcs[1])
        for (arc in arcs.drop(2)) {
            if (arc == 0) {
                body.write(0)
                continue
            }
            val encoded = ArrayList<Int>()
            var value = arc
            while (value > 0) {
                encoded.add(value and 0x7F)
                value = value ushr 7
            }
            for (i in encoded.lastIndex downTo 0) {
                body.write(encoded[i] or (if (i == 0) 0 else 0x80))
            }
        }
        return tlv(0x06, body.toByteArray())
    }

    private fun tlv(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(content.size + 6)
        out.write(tag)
        writeLength(out, content.size)
        out.write(content)
        return out.toByteArray()
    }

    private fun writeLength(out: ByteArrayOutputStream, length: Int) {
        when {
            length < 0x80 -> out.write(length)
            length <= 0xFF -> {
                out.write(0x81)
                out.write(length)
            }
            length <= 0xFFFF -> {
                out.write(0x82)
                out.write(length ushr 8)
                out.write(length)
            }
            else -> {
                out.write(0x83)
                out.write(length ushr 16)
                out.write(length ushr 8)
                out.write(length)
            }
        }
    }

    private fun concat(parts: Array<out ByteArray>): ByteArray {
        val out = ByteArrayOutputStream(parts.sumOf { it.size })
        for (part in parts) out.write(part)
        return out.toByteArray()
    }
}
