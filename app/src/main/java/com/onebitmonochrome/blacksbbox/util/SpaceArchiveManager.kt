package com.onebitmonochrome.blacksbbox.util

import android.content.Context
import android.net.Uri
import android.text.format.Formatter
import com.onebitmonochrome.blacksbbox.data.CloneStore
import org.json.JSONArray
import org.json.JSONObject
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.core.env.BEnvironment
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Ported from AppTwin's SpaceArchiveCodec & SpaceBackupRegistry.
 * Creates and restores SHA-256 verified ZIP backups of a Space's actual clone data.
 */
object SpaceArchiveManager {

    private const val DIR_NAME = "space_backups"
    private const val REGISTRY_FILE = "registry.json"
    private const val MANIFEST_ENTRY = "manifest.json"
    private const val INDEX_ENTRY = "index.json"
    private const val BUFFER_SIZE = 16 * 1024
    private const val MAX_ENTRY_BYTES = 512L * 1024 * 1024

    data class BackupRecord(
        val id: String,
        val groupId: Long,
        val groupName: String,
        val fileName: String,
        val filePath: String,
        val bytes: Long,
        val cloneCount: Int,
        val createdAt: Long
    ) {
        val accessible: Boolean get() = File(filePath).let { it.exists() && it.canRead() && it.length() > 0L }
    }

    data class RestoreResult(
        val restoredFiles: Int,
        val verifiedFiles: Int,
        val failedVerification: Int,
        val cloneCount: Int,
        val groupName: String
    )

    private val lock = Any()

    fun backupDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun listBackups(context: Context, groupId: Long? = null): List<BackupRecord> = synchronized(lock) {
        val all = loadRegistryLocked(context)
        val filtered = if (groupId == null) all else all.filter { it.groupId == groupId }
        filtered.sortedByDescending { it.createdAt }
    }

    fun calculateCloneBytes(userId: Int, packageName: String): Long {
        var total = 0L
        val dirs = listOfNotNull(
            runCatching { BEnvironment.getDataDir(packageName, userId) }.getOrNull(),
            runCatching { BEnvironment.getDeDataDir(packageName, userId) }.getOrNull(),
            runCatching { BEnvironment.getExternalDataDir(packageName, userId) }.getOrNull()
        ).distinctBy { it.absolutePath }
        for (dir in dirs) {
            total += dirSize(dir)
        }
        return total
    }

    fun calculateSpaceBytes(groupId: Long): Long =
        CloneStore.groupClones(groupId)
            .filterNot { CloneStore.isHelper(it.packageName) }
            .sumOf { calculateCloneBytes(it.userId, it.packageName) }

    fun formatBytes(context: Context, bytes: Long): String =
        Formatter.formatShortFileSize(context, bytes.coerceAtLeast(0L))

    fun createBackup(context: Context, groupId: Long): BackupRecord {
        val group = CloneStore.groups().firstOrNull { it.id == groupId }
            ?: throw IOException("Space not found")
        val clones = CloneStore.groupClones(groupId).filterNot { CloneStore.isHelper(it.packageName) }

        val id = UUID.randomUUID().toString()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeName = group.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24).ifBlank { "space" }
        val fileName = "swiftspace_${safeName}_$stamp.zip"
        val outFile = File(backupDir(context), fileName)
        val tmpFile = File(backupDir(context), "$fileName.tmp")

        val manifest = JSONObject()
            .put("version", 1)
            .put("id", id)
            .put("groupId", group.id)
            .put("groupName", group.name)
            .put("createdAt", System.currentTimeMillis())
            .put("clones", JSONArray().apply {
                clones.forEach { c ->
                    put(
                        JSONObject()
                            .put("userId", c.userId)
                            .put("pkg", c.packageName)
                            .put("label", c.label ?: c.packageName)
                    )
                }
            })

        val indexArray = JSONArray()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(tmpFile))).use { zip ->
            zip.setLevel(5)
            writeBytesEntry(zip, MANIFEST_ENTRY, manifest.toString().toByteArray(Charsets.UTF_8))

            for (clone in clones) {
                val roots = mapOf(
                    "data" to runCatching { BEnvironment.getDataDir(clone.packageName, clone.userId) }.getOrNull(),
                    "de" to runCatching { BEnvironment.getDeDataDir(clone.packageName, clone.userId) }.getOrNull()
                )
                for ((kind, root) in roots) {
                    if (root == null || !root.exists() || !root.isDirectory) continue
                    val prefix = "payload/${clone.userId}/${clone.packageName}/$kind"
                    root.walkTopDown()
                        .filter { it.isFile && it.canRead() && !it.name.endsWith(".sock") }
                        .forEach { file ->
                            // Skip noisy volatile caches to keep backups compact & reliable
                            val rel = file.relativeTo(root).path.replace('\\', '/')
                            if (rel.startsWith("cache/") || rel.startsWith("code_cache/") || rel.contains("..")) return@forEach
                            val entryName = "$prefix/$rel"
                            val digest = MessageDigest.getInstance("SHA-256")
                            var written = 0L
                            runCatching {
                                zip.putNextEntry(ZipEntry(entryName))
                                BufferedInputStream(FileInputStream(file)).use { input ->
                                    val buf = ByteArray(BUFFER_SIZE)
                                    while (true) {
                                        val n = input.read(buf)
                                        if (n < 0) break
                                        zip.write(buf, 0, n)
                                        digest.update(buf, 0, n)
                                        written += n
                                    }
                                }
                                zip.closeEntry()
                                indexArray.put(
                                    JSONObject()
                                        .put("path", entryName)
                                        .put("size", written)
                                        .put("sha256", digest.digest().joinToString("") { "%02x".format(it) })
                                )
                            }
                        }
                }
            }
            writeBytesEntry(zip, INDEX_ENTRY, indexArray.toString().toByteArray(Charsets.UTF_8))
            zip.finish()
        }

        if (!tmpFile.renameTo(outFile)) {
            tmpFile.copyTo(outFile, overwrite = true)
            tmpFile.delete()
        }

        val record = BackupRecord(
            id = id,
            groupId = group.id,
            groupName = group.name,
            fileName = fileName,
            filePath = outFile.absolutePath,
            bytes = outFile.length(),
            cloneCount = clones.size,
            createdAt = System.currentTimeMillis()
        )
        synchronized(lock) {
            val list = loadRegistryLocked(context).toMutableList()
            list.add(0, record)
            saveRegistryLocked(context, list)
        }
        // Mirror backup to the user's configured global SAF backup folder (best effort)
        runCatching {
            if (EncryptedBackupManager.getBackupFolderUri(context) != null && outFile.length() <= 64L * 1024 * 1024) {
                EncryptedBackupManager.mirrorFileToGlobalFolder(
                    context,
                    fileName,
                    "application/zip",
                    outFile.readBytes()
                )
            }
        }
        return record
    }

    private fun readExpectedHashes(archive: File): Map<String, String> {
        val map = HashMap<String, String>()
        runCatching {
            ZipInputStream(BufferedInputStream(FileInputStream(archive))).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.name == INDEX_ENTRY) {
                        val raw = zip.bufferedReader(Charsets.UTF_8).readText()
                        val arr = JSONArray(raw)
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val path = obj.optString("path")
                            val sha = obj.optString("sha256")
                            if (path.isNotBlank() && sha.length == 64) {
                                map[path] = sha.lowercase(Locale.US)
                            }
                        }
                        zip.closeEntry()
                        break
                    }
                    zip.closeEntry()
                }
            }
        }
        return map
    }

    fun restoreBackup(context: Context, record: BackupRecord): RestoreResult {
        val archive = File(record.filePath)
        if (!archive.exists()) throw IOException("Backup file is missing")
        val expectedHashes = readExpectedHashes(archive)
        var restored = 0
        var verified = 0
        var failedVerify = 0
        val stoppedPkgs = HashSet<Pair<Int, String>>()
        ZipInputStream(BufferedInputStream(FileInputStream(archive))).use { zip ->
            val buf = ByteArray(BUFFER_SIZE)
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                if (entry.isDirectory || !name.startsWith("payload/") || name.contains("..")) {
                    zip.closeEntry()
                    continue
                }
                val parts = name.split("/", limit = 5)
                if (parts.size < 5) {
                    zip.closeEntry()
                    continue
                }
                val userId = parts[1].toIntOrNull()
                if (userId == null) { zip.closeEntry(); continue }
                val pkg = parts[2]
                val kind = parts[3]
                val rel = parts[4]
                if (rel.startsWith("/") || rel.contains("..")) {
                    zip.closeEntry()
                    continue
                }
                val targetRoot = when (kind) {
                    "data" -> runCatching { BEnvironment.getDataDir(pkg, userId) }.getOrNull()
                    "de" -> runCatching { BEnvironment.getDeDataDir(pkg, userId) }.getOrNull()
                    else -> null
                }
                if (targetRoot == null) { zip.closeEntry(); continue }
                if (stoppedPkgs.add(userId to pkg)) {
                    runCatching { BlackBoxCore.getBPackageManager().stopPackage(pkg, userId) }
                }
                val dest = File(targetRoot, rel)
                val canonicalRoot = targetRoot.canonicalPath
                if (!dest.canonicalPath.startsWith(canonicalRoot)) {
                    zip.closeEntry()
                    continue
                }
                dest.parentFile?.mkdirs()
                val tmp = File(dest.parentFile, dest.name + ".ss_tmp")
                val digest = MessageDigest.getInstance("SHA-256")
                var total = 0L
                FileOutputStream(tmp).use { out ->
                    while (true) {
                        val n = zip.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_ENTRY_BYTES) {
                            tmp.delete()
                            throw IOException("Archive entry exceeds safety limit")
                        }
                        out.write(buf, 0, n)
                        digest.update(buf, 0, n)
                    }
                }
                val expected = expectedHashes[name]
                if (expected != null) {
                    val actual = digest.digest().joinToString("") { "%02x".format(it) }
                    if (actual != expected) {
                        tmp.delete()
                        failedVerify++
                        zip.closeEntry()
                        continue
                    }
                    verified++
                }
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
                restored++
                zip.closeEntry()
            }
        }
        return RestoreResult(restored, verified, failedVerify, record.cloneCount, record.groupName)
    }

    fun exportBackupToUri(context: Context, record: BackupRecord, uri: Uri): Boolean = runCatching {
        val src = File(record.filePath)
        if (!src.exists()) return false
        context.contentResolver.openOutputStream(uri)?.use { out ->
            src.inputStream().use { input -> input.copyTo(out) }
        } ?: return false
        true
    }.getOrDefault(false)

    fun deleteBackup(context: Context, record: BackupRecord): Boolean {
        runCatching { File(record.filePath).delete() }
        synchronized(lock) {
            val next = loadRegistryLocked(context).filterNot { it.id == record.id }
            saveRegistryLocked(context, next)
        }
        return true
    }

    private fun writeBytesEntry(zip: ZipOutputStream, name: String, data: ByteArray) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(data)
        zip.closeEntry()
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        var sum = 0L
        dir.walkTopDown().forEach { if (it.isFile) sum += it.length() }
        return sum
    }

    private fun registryFile(context: Context): File = File(backupDir(context), REGISTRY_FILE)

    private fun loadRegistryLocked(context: Context): List<BackupRecord> {
        val f = registryFile(context)
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        BackupRecord(
                            id = o.optString("id"),
                            groupId = o.optLong("groupId"),
                            groupName = o.optString("groupName"),
                            fileName = o.optString("fileName"),
                            filePath = o.optString("filePath"),
                            bytes = o.optLong("bytes"),
                            cloneCount = o.optInt("cloneCount"),
                            createdAt = o.optLong("createdAt")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveRegistryLocked(context: Context, list: List<BackupRecord>) {
        val arr = JSONArray()
        for (r in list) {
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("groupId", r.groupId)
                    .put("groupName", r.groupName)
                    .put("fileName", r.fileName)
                    .put("filePath", r.filePath)
                    .put("bytes", r.bytes)
                    .put("cloneCount", r.cloneCount)
                    .put("createdAt", r.createdAt)
            )
        }
        registryFile(context).writeText(arr.toString(), Charsets.UTF_8)
    }
}
