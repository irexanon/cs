package com.onebitmonochrome.blacksbbox.util

import android.content.Context
import android.os.Process
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Ported from AppTwin's GuestCrashJournal.
 * Synchronous, bounded crash storage in noBackupFilesDir so crashes survive process death.
 */
object GuestCrashJournal {

    private const val DIR_NAME = "crash_journal"
    private const val FILE_NAME = "crashes.json"
    private const val MAX_ENTRIES = 30
    private const val MAX_STACK_CHARS = 8_000

    data class CrashEntry(
        val id: String,
        val timestampMs: Long,
        val processName: String,
        val threadName: String,
        val exceptionClass: String,
        val message: String,
        val stackTrace: String
    ) {
        fun formatted(): String {
            val date = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestampMs))
            return buildString {
                appendLine("==== CRASH [$date] ($processName / $threadName) ====")
                appendLine("$exceptionClass: $message")
                appendLine(stackTrace)
            }
        }
    }

    private val lock = Any()
    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        synchronized(lock) {
            if (installed) return
            val appCtx = context.applicationContext
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    record(appCtx, "pid-${Process.myPid()}", thread.name, throwable)
                }
                previous?.uncaughtException(thread, throwable)
            }
            installed = true
        }
    }

    fun record(context: Context, processName: String, threadName: String, throwable: Throwable) {
        synchronized(lock) {
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            val redactedStack = GuestCrashRedactor.redact(sw.toString()).take(MAX_STACK_CHARS)
            val redactedMsg = GuestCrashRedactor.redact(throwable.message.orEmpty()).take(500)
            val entry = CrashEntry(
                id = UUID.randomUUID().toString(),
                timestampMs = System.currentTimeMillis(),
                processName = processName,
                threadName = threadName,
                exceptionClass = throwable.javaClass.name,
                message = redactedMsg,
                stackTrace = redactedStack
            )
            val list = loadLocked(context).toMutableList()
            list.add(0, entry)
            saveLocked(context, list.take(MAX_ENTRIES))
        }
    }

    fun list(context: Context): List<CrashEntry> = synchronized(lock) { loadLocked(context) }

    fun clear(context: Context) = synchronized(lock) {
        runCatching { journalFile(context).delete() }
    }

    fun exportText(context: Context, redact: Boolean = true): String {
        val entries = list(context)
        if (entries.isEmpty()) return ""
        val raw = entries.joinToString("\n") { it.formatted() }
        return if (redact) GuestCrashRedactor.redact(raw) else raw
    }

    private fun journalFile(context: Context): File {
        val dir = File(context.applicationContext.noBackupFilesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, FILE_NAME)
    }

    private fun loadLocked(context: Context): List<CrashEntry> {
        val file = journalFile(context)
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        CrashEntry(
                            id = o.optString("id"),
                            timestampMs = o.optLong("ts"),
                            processName = o.optString("proc"),
                            threadName = o.optString("thread"),
                            exceptionClass = o.optString("cls"),
                            message = o.optString("msg"),
                            stackTrace = o.optString("stack")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveLocked(context: Context, entries: List<CrashEntry>) {
        val arr = JSONArray()
        for (e in entries) {
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("ts", e.timestampMs)
                    .put("proc", e.processName)
                    .put("thread", e.threadName)
                    .put("cls", e.exceptionClass)
                    .put("msg", e.message)
                    .put("stack", e.stackTrace)
            )
        }
        val file = journalFile(context)
        val tmp = File(file.parentFile, "$FILE_NAME.tmp")
        tmp.writeText(arr.toString(), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(arr.toString(), Charsets.UTF_8)
            tmp.delete()
        }
    }
}
