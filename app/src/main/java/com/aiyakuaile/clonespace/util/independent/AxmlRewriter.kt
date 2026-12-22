package com.aiyakuaile.clonespace.util.independent

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Binary AndroidManifest.xml (AXML) package rename, plus the matching
 * resources.arsc package-name patch.
 *
 * Only manifest identity strings are rewritten; class names in dex and in
 * resources are untouched:
 * - `manifest package` -> new package; `sharedUserId` removed (a different
 *   signature can never join the original's shared uid).
 * - Provider `authorities`: every authority declared here belongs to the
 *   original, so all are moved under the new package (prefix swap when the
 *   authority starts with the original package, otherwise the new package
 *   is prepended) to avoid duplicate-authority install failures.
 * - Permissions/groups/trees *defined* in this manifest are renamed the
 *   same way (duplicate permission definitions with a different cert fail
 *   installation), and references to them (`uses-permission`, component
 *   `permission`/`readPermission`/`writePermission`, `permissionGroup`)
 *   follow. References to permissions defined elsewhere are left alone.
 * - `taskAffinity` / `process` values prefixed by the original package
 *   follow the rename so tasks/processes do not merge with the original.
 * - Relative component class names (`.MainActivity`, `MainActivity`) are
 *   expanded against the *original* package: the system would otherwise
 *   resolve them against the new package and find no such class. Fully
 *   qualified class names are not modified.
 * - Custom intent action/category names and meta-data keys are deliberately
 *   left as-is so they keep matching the strings compiled into dex.
 *
 * Implementation: parse chunks, append replacement strings to the string
 * pool (original strings keep their indices, so shared strings are never
 * mutated for other uses), patch only the targeted attribute entries in
 * start-element chunks, copy every other chunk verbatim.
 */
internal object AxmlRewriter {

    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

    private const val RES_XML_TYPE = 0x0003
    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_XML_START_ELEMENT_TYPE = 0x0102
    private const val UTF8_FLAG = 0x00000100
    private const val SORTED_FLAG = 0x00000001
    private const val TYPE_STRING = 0x03
    private const val NO_INDEX = -1

    private class Chunk(val type: Int, val offset: Int, val headerSize: Int, val size: Int)

    private class Attr(
        val index: Int,
        val offsetInChunk: Int,
        val nsIndex: Int,
        val nameIndex: Int,
        val rawValueIndex: Int,
        val dataType: Int,
        val data: Int
    )

    private class StartElement(
        val chunk: Chunk,
        val nameIndex: Int,
        val attributeStart: Int,
        val attributeSize: Int,
        val attrs: List<Attr>
    )

    private class StringPool(
        val chunk: Chunk,
        val strings: List<String>,
        val styleCount: Int,
        val flags: Int,
        val styleOffsets: IntArray,
        val styleData: ByteArray
    )

    /** Permission/group names defined by one manifest. */
    class DefinedNames(
        val permissions: Set<String>,
        val groups: Set<String>
    )

    /**
     * Names defined by [axml] alone. Split installs collect these from the
     * base and every split first, then pass the union to [rewriteManifest]
     * for each file: a permission defined in the base but referenced from a
     * feature split (or vice versa) must be renamed in both places, which a
     * single-file pass cannot see.
     */
    fun collectDefinedNames(axml: ByteArray): DefinedNames {
        val buf = ByteBuffer.wrap(axml).order(ByteOrder.LITTLE_ENDIAN)
        require(axml.size >= 8) { "AndroidManifest.xml too small (${axml.size} bytes)" }
        val fileHeaderSize = buf.getShort(2).toInt() and 0xFFFF
        require(fileHeaderSize in 8..axml.size) { "bad AXML header size $fileHeaderSize" }
        val chunks = parseChunks(buf, fileHeaderSize, axml.size)
        val poolChunk = chunks.firstOrNull { it.type == RES_STRING_POOL_TYPE }
            ?: throw IllegalArgumentException("AXML has no string pool")
        val pool = parseStringPool(buf, axml, poolChunk)

        fun stringAt(index: Int): String? =
            if (index == NO_INDEX) null else pool.strings.getOrNull(index)

        val permissions = HashSet<String>()
        val groups = HashSet<String>()
        for (chunk in chunks) {
            if (chunk.type != RES_XML_START_ELEMENT_TYPE) continue
            val element = parseStartElement(buf, chunk)
            val target = when (stringAt(element.nameIndex)) {
                "permission" -> permissions
                "permission-group", "permission-tree" -> groups
                else -> null
            } ?: continue
            for (attr in element.attrs) {
                val ns = stringAt(attr.nsIndex)
                if (ns != null && ns != ANDROID_NS) continue
                if (stringAt(attr.nameIndex) != "name") continue
                val value = stringAt(attr.rawValueIndex)
                    ?: if (attr.dataType == TYPE_STRING) stringAt(attr.data) else null
                if (value != null) target.add(value)
            }
        }
        return DefinedNames(permissions, groups)
    }

    fun rewriteManifest(
        axml: ByteArray,
        origPackage: String,
        newPackage: String,
        extraDefined: DefinedNames? = null,
        labelOverride: String? = null
    ): ByteArray {
        val buf = ByteBuffer.wrap(axml).order(ByteOrder.LITTLE_ENDIAN)
        require(axml.size >= 8) { "AndroidManifest.xml too small (${axml.size} bytes)" }
        val fileType = buf.getShort(0).toInt() and 0xFFFF
        val fileHeaderSize = buf.getShort(2).toInt() and 0xFFFF
        require(fileType == RES_XML_TYPE) {
            "not a binary AndroidManifest.xml (type=0x${fileType.toString(16)})"
        }
        require(fileHeaderSize in 8..axml.size) { "bad AXML header size $fileHeaderSize" }

        val chunks = parseChunks(buf, fileHeaderSize, axml.size)
        val poolChunk = chunks.firstOrNull { it.type == RES_STRING_POOL_TYPE }
            ?: throw IllegalArgumentException("AXML has no string pool")
        val pool = parseStringPool(buf, axml, poolChunk)
        val elements = chunks
            .filter { it.type == RES_XML_START_ELEMENT_TYPE }
            .map { parseStartElement(buf, it) }

        fun stringAt(index: Int): String? =
            if (index == NO_INDEX) null else pool.strings.getOrNull(index)

        fun attrName(attr: Attr): String? = stringAt(attr.nameIndex)
        fun attrValue(attr: Attr): String? =
            stringAt(attr.rawValueIndex)
                ?: if (attr.dataType == TYPE_STRING) stringAt(attr.data) else null
        fun isAndroidAttr(attr: Attr): Boolean {
            val ns = stringAt(attr.nsIndex)
            return ns == null || ns == ANDROID_NS
        }
        fun elementName(element: StartElement): String? = stringAt(element.nameIndex)

        // Permissions defined by this manifest must move with it; references
        // to exactly those names follow, external references stay untouched.
        // Split installs seed the sets with the union across base+splits.
        val definedPermissions = HashSet<String>(extraDefined?.permissions.orEmpty())
        val definedGroups = HashSet<String>(extraDefined?.groups.orEmpty())
        for (element in elements) {
            val target = when (elementName(element)) {
                "permission" -> definedPermissions
                "permission-group", "permission-tree" -> definedGroups
                else -> null
            } ?: continue
            for (attr in element.attrs) {
                if (isAndroidAttr(attr) && attrName(attr) == "name") {
                    attrValue(attr)?.let { target.add(it) }
                }
            }
        }

        fun moveUnderNewPackage(value: String): String =
            if (value == origPackage || value.startsWith("$origPackage.")) {
                newPackage + value.removePrefix(origPackage)
            } else {
                "$newPackage.$value"
            }

        fun rewritePrefix(value: String): String =
            if (value == origPackage || value.startsWith("$origPackage.")) {
                newPackage + value.removePrefix(origPackage)
            } else {
                value
            }

        fun expandClassName(value: String): String = when {
            value.startsWith(".") -> origPackage + value
            '.' !in value -> "$origPackage.$value"
            else -> value
        }

        // chunk offset -> (attr index -> replacement value, attr indices to drop)
        val replacements = HashMap<Int, MutableMap<Int, String>>()
        val removals = HashMap<Int, MutableSet<Int>>()
        fun replace(element: StartElement, attr: Attr, newValue: String) {
            if (attrValue(attr) == newValue) return
            replacements.getOrPut(element.chunk.offset) { HashMap() }[attr.index] = newValue
        }
        fun remove(element: StartElement, attr: Attr) {
            removals.getOrPut(element.chunk.offset) { HashSet() }.add(attr.index)
        }

        var sawManifestPackage = false
        for (element in elements) {
            val name = elementName(element) ?: continue
            for (attr in element.attrs) {
                if (!isAndroidAttr(attr)) {
                    // The only no-namespace attribute we touch is manifest package.
                    if (name == "manifest" && attrName(attr) == "package") {
                        val value = attrValue(attr)
                        require(value == origPackage) {
                            "manifest package '$value' != expected '$origPackage'"
                        }
                        sawManifestPackage = true
                        replace(element, attr, newPackage)
                    }
                    continue
                }
                val value = attrValue(attr) ?: continue
                when (attrName(attr)) {
                    "package" -> if (name == "manifest") {
                        require(value == origPackage) {
                            "manifest package '$value' != expected '$origPackage'"
                        }
                        sawManifestPackage = true
                        replace(element, attr, newPackage)
                    }
                    "sharedUserId" -> if (name == "manifest") remove(element, attr)
                    "authorities" -> if (name == "provider") {
                        replace(
                            element, attr,
                            value.split(';').joinToString(";") {
                                moveUnderNewPackage(it.trim())
                            }
                        )
                    }
                    "name" -> when (name) {
                        "permission", "permission-group", "permission-tree" ->
                            replace(element, attr, moveUnderNewPackage(value))
                        "uses-permission", "uses-permission-sdk-23",
                        "uses-permission-sdk-m" ->
                            if (value in definedPermissions) {
                                replace(element, attr, moveUnderNewPackage(value))
                            }
                        "application", "activity", "activity-alias", "service",
                        "receiver", "provider", "instrumentation" ->
                            replace(element, attr, expandClassName(value))
                        "package" -> // <queries><package android:name="..."/>
                            if (value == origPackage) replace(element, attr, newPackage)
                    }
                    "targetActivity" -> replace(element, attr, expandClassName(value))
                    "backupAgent", "manageSpaceActivity", "appComponentFactory",
                    "zygotePreloadName" ->
                        if (name == "application") {
                            replace(element, attr, expandClassName(value))
                        }
                    "targetPackage" ->
                        if ((name == "instrumentation" || name == "overlay") &&
                            value == origPackage
                        ) {
                            replace(element, attr, newPackage)
                        }
                    "permission", "readPermission", "writePermission" ->
                        if (value in definedPermissions) {
                            replace(element, attr, moveUnderNewPackage(value))
                        }
                    "permissionGroup" ->
                        if (value in definedGroups) {
                            replace(element, attr, moveUnderNewPackage(value))
                        }
                    "taskAffinity", "process" ->
                        replace(element, attr, rewritePrefix(value))
                    // Shell generation: literal application/activity labels
                    // become the clone's desktop name. Resource references
                    // have no string value here and stay untouched.
                    "label" -> if (labelOverride != null &&
                        (name == "application" || name == "activity" ||
                            name == "activity-alias")
                    ) {
                        replace(element, attr, labelOverride)
                    }
                }
            }
        }
        require(sawManifestPackage) { "manifest element has no package attribute" }

        // Assign string-pool indices for replacement values, reusing existing
        // strings where possible and appending the rest.
        val indexByString = HashMap<String, Int>()
        pool.strings.forEachIndexed { index, s -> indexByString.putIfAbsent(s, index) }
        val appended = ArrayList<String>()
        fun indexFor(value: String): Int = indexByString.getOrPut(value) {
            pool.strings.size + appended.size.also { appended.add(value) }
        }
        val replacementIndices = HashMap<Int, Map<Int, Int>>()
        for ((chunkOffset, byAttr) in replacements) {
            replacementIndices[chunkOffset] =
                byAttr.mapValues { (_, value) -> indexFor(value) }
        }

        val out = ByteArrayOutputStream(axml.size + appended.sumOf { it.length * 2 + 8 })
        // File header; total size patched in at the end.
        out.write(axml, 0, fileHeaderSize)
        for (chunk in chunks) {
            when {
                chunk.offset == poolChunk.offset ->
                    out.write(buildStringPool(pool, pool.strings + appended))
                chunk.type == RES_XML_START_ELEMENT_TYPE &&
                    (replacementIndices.containsKey(chunk.offset) ||
                        removals.containsKey(chunk.offset)) ->
                    out.write(
                        buildStartElement(
                            axml, chunk,
                            replacementIndices[chunk.offset].orEmpty(),
                            removals[chunk.offset].orEmpty()
                        )
                    )
                else -> out.write(axml, chunk.offset, chunk.size)
            }
        }
        val result = out.toByteArray()
        ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN).putInt(4, result.size)
        return result
    }

    private fun parseChunks(buf: ByteBuffer, start: Int, end: Int): List<Chunk> {
        val chunks = ArrayList<Chunk>()
        var offset = start
        while (offset + 8 <= end) {
            val type = buf.getShort(offset).toInt() and 0xFFFF
            val headerSize = buf.getShort(offset + 2).toInt() and 0xFFFF
            val size = buf.getInt(offset + 4)
            require(size >= 8 && offset + size <= end) {
                "bad AXML chunk at $offset (type=0x${type.toString(16)}, size=$size)"
            }
            chunks.add(Chunk(type, offset, headerSize, size))
            offset += size
        }
        return chunks
    }

    private fun parseStringPool(buf: ByteBuffer, axml: ByteArray, chunk: Chunk): StringPool {
        require(chunk.headerSize >= 28 && chunk.size >= 28) { "bad string pool chunk" }
        val base = chunk.offset
        val stringCount = buf.getInt(base + 8)
        val styleCount = buf.getInt(base + 12)
        val flags = buf.getInt(base + 16)
        val stringsStart = buf.getInt(base + 20)
        val stylesStart = buf.getInt(base + 24)
        require(stringCount >= 0 && styleCount >= 0) { "bad string pool counts" }
        require(stringsStart in chunk.headerSize..chunk.size) { "bad stringsStart" }

        val utf8 = flags and UTF8_FLAG != 0
        val strings = ArrayList<String>(stringCount)
        for (i in 0 until stringCount) {
            val rel = buf.getInt(base + chunk.headerSize + i * 4)
            val pos = base + stringsStart + rel
            require(pos in base until base + chunk.size) { "string offset out of range" }
            strings.add(if (utf8) decodeUtf8String(buf, pos) else decodeUtf16String(buf, pos))
        }
        val styleOffsets = IntArray(styleCount) { i ->
            buf.getInt(base + chunk.headerSize + (stringCount + i) * 4)
        }
        require(styleCount == 0 || stylesStart in 1 until chunk.size) {
            "string pool declares styles but stylesStart=$stylesStart is invalid"
        }
        val styleData = if (styleCount > 0) {
            axml.copyOfRange(base + stylesStart, base + chunk.size)
        } else {
            ByteArray(0)
        }
        return StringPool(chunk, strings, styleCount, flags, styleOffsets, styleData)
    }

    private fun decodeUtf8String(buf: ByteBuffer, start: Int): String {
        var pos = start
        // First length is the UTF-16 code-unit count; skip it.
        pos += utf8LengthSize(buf.get(pos).toInt() and 0xFF)
        val byteCount: Int
        val first = buf.get(pos).toInt() and 0xFF
        if (first and 0x80 != 0) {
            byteCount = ((first and 0x7F) shl 8) or (buf.get(pos + 1).toInt() and 0xFF)
            pos += 2
        } else {
            byteCount = first
            pos += 1
        }
        val bytes = ByteArray(byteCount)
        for (i in 0 until byteCount) bytes[i] = buf.get(pos + i)
        return String(bytes, Charsets.UTF_8)
    }

    private fun utf8LengthSize(firstByte: Int): Int = if (firstByte and 0x80 != 0) 2 else 1

    private fun decodeUtf16String(buf: ByteBuffer, start: Int): String {
        var pos = start
        val first = buf.getShort(pos).toInt() and 0xFFFF
        val charCount: Int
        if (first and 0x8000 != 0) {
            charCount = ((first and 0x7FFF) shl 16) or
                (buf.getShort(pos + 2).toInt() and 0xFFFF)
            pos += 4
        } else {
            charCount = first
            pos += 2
        }
        val chars = CharArray(charCount)
        for (i in 0 until charCount) {
            chars[i] = buf.getShort(pos + i * 2).toInt().toChar()
        }
        return String(chars)
    }

    private fun buildStringPool(pool: StringPool, strings: List<String>): ByteArray {
        val utf8 = pool.flags and UTF8_FLAG != 0
        val encoded = strings.map { if (utf8) encodeUtf8String(it) else encodeUtf16String(it) }
        val headerSize = 28
        val stringsStart = headerSize + (strings.size + pool.styleCount) * 4
        val stringDataSize = encoded.sumOf { it.size }
        val stylesStart = if (pool.styleCount > 0) {
            align4(stringsStart + stringDataSize)
        } else {
            0
        }
        val totalSize = align4(
            if (pool.styleCount > 0) {
                stylesStart + pool.styleData.size
            } else {
                stringsStart + stringDataSize
            }
        )
        val bytes = ByteArray(totalSize)
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(0, RES_STRING_POOL_TYPE.toShort())
        buf.putShort(2, headerSize.toShort())
        buf.putInt(4, totalSize)
        buf.putInt(8, strings.size)
        buf.putInt(12, pool.styleCount)
        // Appended strings are not in sorted order; drop SORTED_FLAG (1)
        // so index-based access stays the only assumption.
        buf.putInt(16, pool.flags and SORTED_FLAG.inv())
        buf.putInt(20, stringsStart)
        buf.putInt(24, stylesStart)
        var rel = 0
        encoded.forEachIndexed { i, data ->
            buf.putInt(headerSize + i * 4, rel)
            data.copyInto(bytes, stringsStart + rel)
            rel += data.size
        }
        pool.styleOffsets.forEachIndexed { i, offset ->
            buf.putInt(headerSize + (strings.size + i) * 4, offset)
        }
        if (pool.styleCount > 0) {
            pool.styleData.copyInto(bytes, stylesStart)
        }
        return bytes
    }

    private fun encodeUtf8String(value: String): ByteArray {
        val utf8Bytes = value.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream(utf8Bytes.size + 5)
        writeUtf8Length(out, value.length)
        writeUtf8Length(out, utf8Bytes.size)
        out.write(utf8Bytes)
        out.write(0)
        return out.toByteArray()
    }

    private fun writeUtf8Length(out: ByteArrayOutputStream, length: Int) {
        if (length <= 0x7F) {
            out.write(length)
        } else {
            out.write(0x80 or (length shr 8))
            out.write(length and 0xFF)
        }
    }

    private fun encodeUtf16String(value: String): ByteArray {
        val out = ByteArrayOutputStream(value.length * 2 + 6)
        val length = value.length
        if (length <= 0x7FFF) {
            writeShortLe(out, length)
        } else {
            writeShortLe(out, 0x8000 or (length shr 16))
            writeShortLe(out, length and 0xFFFF)
        }
        for (c in value) writeShortLe(out, c.code)
        writeShortLe(out, 0)
        return out.toByteArray()
    }

    private fun writeShortLe(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value shr 8) and 0xFF)
    }

    private fun parseStartElement(buf: ByteBuffer, chunk: Chunk): StartElement {
        require(chunk.headerSize >= 16 && chunk.size >= chunk.headerSize + 20) {
            "bad start-element chunk at ${chunk.offset}"
        }
        val ext = chunk.offset + chunk.headerSize
        val nameIndex = buf.getInt(ext + 4)
        val attributeStart = buf.getShort(ext + 8).toInt() and 0xFFFF
        val attributeSize = buf.getShort(ext + 10).toInt() and 0xFFFF
        val attributeCount = buf.getShort(ext + 12).toInt() and 0xFFFF
        require(attributeSize >= 20) { "bad attribute size $attributeSize" }
        val attrs = ArrayList<Attr>(attributeCount)
        for (i in 0 until attributeCount) {
            val attrOffset = ext + attributeStart + i * attributeSize
            require(attrOffset + 20 <= chunk.offset + chunk.size) {
                "attribute out of range in chunk at ${chunk.offset}"
            }
            attrs.add(
                Attr(
                    index = i,
                    offsetInChunk = attrOffset - chunk.offset,
                    nsIndex = buf.getInt(attrOffset),
                    nameIndex = buf.getInt(attrOffset + 4),
                    rawValueIndex = buf.getInt(attrOffset + 8),
                    dataType = buf.get(attrOffset + 15).toInt() and 0xFF,
                    data = buf.getInt(attrOffset + 16)
                )
            )
        }
        return StartElement(chunk, nameIndex, attributeStart, attributeSize, attrs)
    }

    private fun buildStartElement(
        axml: ByteArray,
        chunk: Chunk,
        replacementIndices: Map<Int, Int>,
        removedAttrIndices: Set<Int>
    ): ByteArray {
        val original = axml.copyOfRange(chunk.offset, chunk.offset + chunk.size)
        val buf = ByteBuffer.wrap(original).order(ByteOrder.LITTLE_ENDIAN)
        val ext = chunk.headerSize
        val attributeStart = buf.getShort(ext + 8).toInt() and 0xFFFF
        val attributeSize = buf.getShort(ext + 10).toInt() and 0xFFFF
        val attributeCount = buf.getShort(ext + 12).toInt() and 0xFFFF

        for ((attrIndex, stringIndex) in replacementIndices) {
            val attrOffset = ext + attributeStart + attrIndex * attributeSize
            buf.putInt(attrOffset + 8, stringIndex) // rawValue
            buf.putShort(attrOffset + 12, 8) // typed value size
            buf.put(attrOffset + 14, 0) // res0
            buf.put(attrOffset + 15, TYPE_STRING.toByte())
            buf.putInt(attrOffset + 16, stringIndex)
        }
        if (removedAttrIndices.isEmpty()) return original

        // Drop removed attributes, keep everything else byte-identical, and
        // fix attributeCount plus id/class/style attribute positions.
        val out = ByteArrayOutputStream(original.size)
        val attrsBegin = ext + attributeStart
        out.write(original, 0, attrsBegin)
        for (i in 0 until attributeCount) {
            if (i in removedAttrIndices) continue
            out.write(original, attrsBegin + i * attributeSize, attributeSize)
        }
        val attrsEnd = attrsBegin + attributeCount * attributeSize
        if (attrsEnd < original.size) out.write(original, attrsEnd, original.size - attrsEnd)
        val result = out.toByteArray()
        val resultBuf = ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN)
        resultBuf.putInt(4, result.size)
        resultBuf.putShort(ext + 12, (attributeCount - removedAttrIndices.size).toShort())
        for (fieldOffset in intArrayOf(ext + 14, ext + 16, ext + 18)) {
            val position = resultBuf.getShort(fieldOffset).toInt() and 0xFFFF
            if (position == 0xFFFF) continue
            val shifted = when {
                position in removedAttrIndices -> 0xFFFF
                else -> position - removedAttrIndices.count { it < position }
            }
            resultBuf.putShort(fieldOffset, shifted.toShort())
        }
        return result
    }

    private fun align4(value: Int): Int = (value + 3) and 3.inv()
}

/**
 * Patches the package name stored in resources.arsc table package chunks.
 * Without this, `Resources.getIdentifier(..., packageName)` and friends
 * still see the original name. The field is a fixed 128-char UTF-16 array,
 * so names longer than 127 chars cannot be stored; in that case the table
 * is returned unchanged and the caller should log it.
 */
internal object ArscPackageNamePatcher {

    private const val RES_TABLE_TYPE = 0x0002
    private const val RES_TABLE_PACKAGE_TYPE = 0x0200
    private const val PACKAGE_NAME_CHARS = 128

    /** Returns the (possibly patched) bytes and whether a patch was applied. */
    fun patch(arsc: ByteArray, origPackage: String, newPackage: String): Pair<ByteArray, Boolean> {
        if (arsc.size < 12 || newPackage.length >= PACKAGE_NAME_CHARS) {
            return arsc to false
        }
        val buf = ByteBuffer.wrap(arsc).order(ByteOrder.LITTLE_ENDIAN)
        if ((buf.getShort(0).toInt() and 0xFFFF) != RES_TABLE_TYPE) return arsc to false
        val headerSize = buf.getShort(2).toInt() and 0xFFFF
        if (headerSize < 12 || headerSize > arsc.size) return arsc to false

        var result: ByteArray? = null
        var offset = headerSize
        while (offset + 8 <= arsc.size) {
            val type = buf.getShort(offset).toInt() and 0xFFFF
            val size = buf.getInt(offset + 4)
            if (size < 8 || offset + size > arsc.size) break
            if (type == RES_TABLE_PACKAGE_TYPE && size >= 12 + PACKAGE_NAME_CHARS * 2) {
                val nameOffset = offset + 12
                val chars = CharArray(PACKAGE_NAME_CHARS) {
                    buf.getShort(nameOffset + it * 2).toInt().toChar()
                }
                val stored = String(chars).substringBefore('\u0000')
                if (stored == origPackage) {
                    val copy = result ?: arsc.copyOf().also { result = it }
                    val copyBuf = ByteBuffer.wrap(copy).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until PACKAGE_NAME_CHARS) {
                        copyBuf.putShort(
                            nameOffset + i * 2,
                            (if (i < newPackage.length) newPackage[i].code else 0).toShort()
                        )
                    }
                }
            }
            offset += size
        }
        val patched = result
        return if (patched != null) patched to true else arsc to false
    }
}

/**
 * Finds the zip entry path(s) backing a named file resource in
 * resources.arsc (e.g. `mipmap/ic_launcher` -> `res/o-.png`).
 *
 * This indirection is required: release builds shorten resource paths,
 * so the shell template contains no `.../ic_launcher.png` entry at all.
 * Matching entry names by suffix silently found nothing and every
 * generated shell kept the template's own launcher icon instead of the
 * clone icon. Resolving through the resource table works regardless of
 * how the paths were shortened. Fail-soft: any parse problem returns an
 * empty set and the caller decides whether that is fatal.
 */
internal object ArscResourcePathFinder {

    private const val RES_TABLE_TYPE = 0x0002
    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_TABLE_PACKAGE_TYPE = 0x0200
    private const val RES_TABLE_TYPE_TYPE = 0x0201
    private const val UTF8_FLAG = 0x00000100
    private const val TYPE_STRING = 0x03
    private const val ENTRY_FLAG_COMPLEX = 0x0001
    private const val ENTRY_FLAG_COMPACT = 0x0008
    private const val TYPE_FLAG_SPARSE = 0x01
    private const val NO_ENTRY = -1

    fun findPaths(arsc: ByteArray, typeName: String, entryName: String): Set<String> {
        return try {
            findPathsOrThrow(arsc, typeName, entryName)
        } catch (t: Throwable) {
            emptySet()
        }
    }

    private fun findPathsOrThrow(
        arsc: ByteArray,
        typeName: String,
        entryName: String
    ): Set<String> {
        require(arsc.size >= 12) { "resources.arsc too small" }
        val buf = ByteBuffer.wrap(arsc).order(ByteOrder.LITTLE_ENDIAN)
        require(u16(buf, 0) == RES_TABLE_TYPE) { "not a resource table" }
        val headerSize = u16(buf, 2)
        require(headerSize in 12..arsc.size) { "bad table header size" }

        var globalStrings: List<String> = emptyList()
        val paths = LinkedHashSet<String>()
        var offset = headerSize
        while (offset + 8 <= arsc.size) {
            val type = u16(buf, offset)
            val chunkHeaderSize = u16(buf, offset + 2)
            val size = buf.getInt(offset + 4)
            require(size >= 8 && offset + size <= arsc.size) { "bad table chunk" }
            when (type) {
                RES_STRING_POOL_TYPE ->
                    globalStrings = parseStringPool(buf, arsc, offset)
                RES_TABLE_PACKAGE_TYPE -> paths.addAll(
                    findInPackage(
                        buf, arsc, offset, chunkHeaderSize, size,
                        globalStrings, typeName, entryName
                    )
                )
            }
            offset += size
        }
        return paths
    }

    private fun findInPackage(
        buf: ByteBuffer,
        arsc: ByteArray,
        packageOffset: Int,
        packageHeaderSize: Int,
        packageSize: Int,
        globalStrings: List<String>,
        typeName: String,
        entryName: String
    ): Set<String> {
        // ResTable_package: header(8) + id(4) + name(128 UTF-16 chars),
        // then typeStrings / lastPublicType / keyStrings offsets.
        require(packageHeaderSize >= 288) { "bad package header size" }
        val typeStringsOffset = buf.getInt(packageOffset + 268)
        val keyStringsOffset = buf.getInt(packageOffset + 276)
        require(typeStringsOffset in packageHeaderSize until packageSize) {
            "bad typeStrings offset"
        }
        require(keyStringsOffset in packageHeaderSize until packageSize) {
            "bad keyStrings offset"
        }
        val typeNames = parseStringPool(buf, arsc, packageOffset + typeStringsOffset)
        val keyNames = parseStringPool(buf, arsc, packageOffset + keyStringsOffset)

        val paths = LinkedHashSet<String>()
        var offset = packageOffset + packageHeaderSize
        val end = packageOffset + packageSize
        while (offset + 8 <= end) {
            val type = u16(buf, offset)
            val chunkHeaderSize = u16(buf, offset + 2)
            val size = buf.getInt(offset + 4)
            require(size >= 8 && offset + size <= end) { "bad package sub-chunk" }
            if (type == RES_TABLE_TYPE_TYPE) {
                collectFromTypeChunk(
                    buf, offset, chunkHeaderSize, size,
                    typeNames, keyNames, globalStrings,
                    typeName, entryName, paths
                )
            }
            offset += size
        }
        return paths
    }

    private fun collectFromTypeChunk(
        buf: ByteBuffer,
        offset: Int,
        headerSize: Int,
        size: Int,
        typeNames: List<String>,
        keyNames: List<String>,
        globalStrings: List<String>,
        typeName: String,
        entryName: String,
        out: MutableSet<String>
    ) {
        require(headerSize >= 20 && headerSize <= size) { "bad type chunk header" }
        val typeId = buf.get(offset + 8).toInt() and 0xFF
        if (typeNames.getOrNull(typeId - 1) != typeName) return
        val typeFlags = buf.get(offset + 9).toInt() and 0xFF
        val entryCount = buf.getInt(offset + 12)
        val entriesStart = buf.getInt(offset + 16)
        require(entryCount >= 0 && entriesStart in headerSize..size) {
            "bad type chunk entries"
        }
        val sparse = typeFlags and TYPE_FLAG_SPARSE != 0
        val offsetsBytes = entryCount * 4
        require(headerSize + offsetsBytes <= size) { "type offsets out of range" }

        for (i in 0 until entryCount) {
            val entryOffset: Int
            if (sparse) {
                // ResTable_sparseTypeEntry: idx u16, offset u16 (offset / 4).
                val raw = buf.getInt(offset + headerSize + i * 4)
                entryOffset = (raw ushr 16) * 4
            } else {
                entryOffset = buf.getInt(offset + headerSize + i * 4)
                if (entryOffset == NO_ENTRY) continue
            }
            require(entryOffset >= 0 && entriesStart + entryOffset + 8 <= size) {
                "entry offset out of range"
            }
            val entry = offset + entriesStart + entryOffset
            val entrySize = u16(buf, entry)
            val entryFlags = u16(buf, entry + 2)
            if (entryFlags and ENTRY_FLAG_COMPLEX != 0 ||
                entryFlags and ENTRY_FLAG_COMPACT != 0
            ) {
                continue
            }
            require(entrySize >= 8) { "bad entry size" }
            val keyIndex = buf.getInt(entry + 4)
            if (keyNames.getOrNull(keyIndex) != entryName) continue
            val value = entry + entrySize
            require(value + 8 <= offset + size) { "entry value out of range" }
            val dataType = buf.get(value + 3).toInt() and 0xFF
            if (dataType != TYPE_STRING) continue
            val path = globalStrings.getOrNull(buf.getInt(value + 4)) ?: continue
            if (path.isNotEmpty()) out.add(path)
        }
    }

    private fun parseStringPool(
        buf: ByteBuffer,
        bytes: ByteArray,
        offset: Int
    ): List<String> {
        require(offset + 28 <= bytes.size) { "string pool out of range" }
        require(u16(buf, offset) == RES_STRING_POOL_TYPE) { "not a string pool" }
        val headerSize = u16(buf, offset + 2)
        val size = buf.getInt(offset + 4)
        val stringCount = buf.getInt(offset + 8)
        val flags = buf.getInt(offset + 16)
        val stringsStart = buf.getInt(offset + 20)
        require(headerSize >= 28 && size >= headerSize && offset + size <= bytes.size) {
            "bad string pool chunk"
        }
        require(stringCount >= 0 && stringsStart in headerSize..size) {
            "bad string pool counts"
        }
        require(headerSize + stringCount * 4 <= size) { "string offsets out of range" }
        val utf8 = flags and UTF8_FLAG != 0
        return List(stringCount) { i ->
            val rel = buf.getInt(offset + headerSize + i * 4)
            val pos = offset + stringsStart + rel
            require(pos in offset until offset + size) { "string offset out of range" }
            if (utf8) decodeUtf8(buf, pos, offset + size)
            else decodeUtf16(buf, pos, offset + size)
        }
    }

    private fun decodeUtf8(buf: ByteBuffer, start: Int, limit: Int): String {
        var pos = start
        // First length is the UTF-16 code-unit count; skip it.
        pos += if ((buf.get(pos).toInt() and 0x80) != 0) 2 else 1
        require(pos < limit) { "utf8 string out of range" }
        val first = buf.get(pos).toInt() and 0xFF
        val byteCount: Int
        if (first and 0x80 != 0) {
            require(pos + 1 < limit) { "utf8 string out of range" }
            byteCount = ((first and 0x7F) shl 8) or (buf.get(pos + 1).toInt() and 0xFF)
            pos += 2
        } else {
            byteCount = first
            pos += 1
        }
        require(byteCount >= 0 && pos + byteCount <= limit) {
            "utf8 string out of range"
        }
        val bytes = ByteArray(byteCount)
        for (i in 0 until byteCount) bytes[i] = buf.get(pos + i)
        return String(bytes, Charsets.UTF_8)
    }

    private fun decodeUtf16(buf: ByteBuffer, start: Int, limit: Int): String {
        var pos = start
        require(pos + 2 <= limit) { "utf16 string out of range" }
        val first = u16(buf, pos)
        val charCount: Int
        if (first and 0x8000 != 0) {
            require(pos + 4 <= limit) { "utf16 string out of range" }
            charCount = ((first and 0x7FFF) shl 16) or u16(buf, pos + 2)
            pos += 4
        } else {
            charCount = first
            pos += 2
        }
        require(charCount >= 0 && pos + charCount * 2 <= limit) {
            "utf16 string out of range"
        }
        val chars = CharArray(charCount) { u16(buf, pos + it * 2).toChar() }
        return String(chars)
    }

    private fun u16(buf: ByteBuffer, offset: Int): Int =
        buf.getShort(offset).toInt() and 0xFFFF
}
