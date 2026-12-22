package com.aiyakuaile.clonespace.util.independent

import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Rebuilds the shell template APK zip with a renamed manifest (and arsc
 * package name), replaced entries (icon/config), dropping the template
 * signature so the result can be re-signed per clone.
 *
 * - v1 signature files (`META-INF/MANIFEST.MF`, `*.SF`, `*.RSA/DSA/EC`) and
 *   Play stamp entries are removed; the v2/v3 signing block disappears with
 *   the rezip itself.
 * - Compression method is preserved per entry: STORED entries (native libs,
 *   resources.arsc) stay STORED so they remain mmap-able, and their data is
 *   realigned (16 KiB for `.so`, 4 bytes otherwise) via local-header extra
 *   field padding, like zipalign.
 * - Entry order is preserved.
 */
internal object ApkRepackager {

    private const val TAG = "IndependentRepack"

    private const val MANIFEST_ENTRY = "AndroidManifest.xml"
    private const val ARSC_ENTRY = "resources.arsc"
    private const val SO_ALIGNMENT = 16 * 1024
    private const val STORED_ALIGNMENT = 4

    fun repackage(
        baseApk: File,
        origPackage: String,
        newPackage: String,
        outFile: File,
        extraDefined: AxmlRewriter.DefinedNames? = null,
        labelOverride: String? = null,
        entryReplacements: Map<String, ByteArray> = emptyMap()
    ) {
        ZipFile(baseApk).use { zip ->
            val manifestEntry = zip.getEntry(MANIFEST_ENTRY)
                ?: throw IllegalArgumentException("$MANIFEST_ENTRY missing in ${baseApk.name}")
            val newManifest = AxmlRewriter.rewriteManifest(
                zip.getInputStream(manifestEntry).use { it.readBytes() },
                origPackage,
                newPackage,
                extraDefined,
                labelOverride
            )

            outFile.parentFile?.mkdirs()
            val counting = CountingOutputStream(FileOutputStream(outFile).buffered())
            ZipOutputStream(counting).use { out ->
                val seen = HashSet<String>()
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val name = entry.name
                    if (entry.isDirectory || !seen.add(name)) continue
                    if (isSignatureEntry(name)) continue

                    val replacement: ByteArray? = when (name) {
                        MANIFEST_ENTRY -> newManifest
                        in entryReplacements -> entryReplacements[name]
                        ARSC_ENTRY -> {
                            val original =
                                zip.getInputStream(entry).use { it.readBytes() }
                            val (patched, applied) = ArscPackageNamePatcher.patch(
                                original, origPackage, newPackage
                            )
                            if (!applied) {
                                Log.w(
                                    TAG,
                                    "resources.arsc package name not patched " +
                                        "(new name too long or table not recognised)"
                                )
                            }
                            patched
                        }
                        else -> null
                    }
                    writeEntry(zip, entry, replacement, counting, out)
                }
                for ((name, bytes) in entryReplacements) {
                    if (name !in seen) {
                        val entry = ZipEntry(name)
                        entry.method = ZipEntry.DEFLATED
                        out.putNextEntry(entry)
                        out.write(bytes)
                        out.closeEntry()
                    }
                }
            }
        }
    }

    private fun writeEntry(
        zip: ZipFile,
        source: ZipEntry,
        replacement: ByteArray?,
        counting: CountingOutputStream,
        out: ZipOutputStream
    ) {
        val name = source.name
        val stored = source.method == ZipEntry.STORED
        val entry = ZipEntry(name)
        entry.time = source.time
        if (stored) {
            val size: Long
            val crc: Long
            if (replacement != null) {
                size = replacement.size.toLong()
                crc = CRC32().apply { update(replacement) }.value
            } else {
                size = source.size
                crc = source.crc
                require(size >= 0 && crc >= 0) { "stored entry $name lacks size/crc" }
            }
            entry.method = ZipEntry.STORED
            entry.size = size
            entry.compressedSize = size
            entry.crc = crc
            val alignment = if (name.endsWith(".so")) SO_ALIGNMENT else STORED_ALIGNMENT
            entry.extra = alignmentExtra(counting.count, name, alignment)
        } else {
            entry.method = ZipEntry.DEFLATED
        }
        out.putNextEntry(entry)
        if (replacement != null) {
            out.write(replacement)
        } else {
            zip.getInputStream(source).use { input -> input.copyTo(out) }
        }
        out.closeEntry()
    }

    /**
     * Extra-field padding so the entry data starts at an [alignment]
     * boundary. Local header is 30 bytes + file name + extra field; the
     * extra field itself needs a 4-byte id/size header, so a padding of
     * 1..3 bytes is bumped by one alignment period.
     */
    private fun alignmentExtra(
        currentOffset: Long,
        name: String,
        alignment: Int
    ): ByteArray? {
        val nameBytes = name.toByteArray(Charsets.UTF_8).size
        val dataOffsetWithoutExtra = currentOffset + 30 + nameBytes
        var padding = ((alignment - (dataOffsetWithoutExtra % alignment)) % alignment).toInt()
        if (padding == 0) return null
        if (padding < 4) padding += alignment
        val extra = ByteArray(padding)
        // Unknown extra-field id 0xFFFF; parsers skip it, zipalign-style.
        extra[0] = 0xFF.toByte()
        extra[1] = 0xFF.toByte()
        val dataSize = padding - 4
        extra[2] = (dataSize and 0xFF).toByte()
        extra[3] = ((dataSize shr 8) and 0xFF).toByte()
        return extra
    }

    private fun isSignatureEntry(name: String): Boolean {
        if (!name.startsWith("META-INF/")) return false
        val leaf = name.removePrefix("META-INF/")
        if (leaf.contains('/')) {
            return leaf.startsWith("com.android.stamp.")
        }
        val upper = leaf.uppercase()
        return upper == "MANIFEST.MF" ||
            upper.endsWith(".SF") ||
            upper.endsWith(".RSA") ||
            upper.endsWith(".DSA") ||
            upper.endsWith(".EC")
    }

    private class CountingOutputStream(out: OutputStream) : FilterOutputStream(out) {
        var count: Long = 0
            private set

        override fun write(b: Int) {
            out.write(b)
            count++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            count += len
        }
    }
}
