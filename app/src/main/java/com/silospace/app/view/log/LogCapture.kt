package com.silospace.app.view.log

import com.silospace.engine.CloneSpaceCore
import com.silospace.engine.core.log.CloneLog

/**
 * Host-side logcat capture for a clone. Guest processes share the host
 * UID, so the host may read their logcat.
 *
 * Capture runs whether or not the clone is still alive: a guest that
 * died silently (native crash, system kill, System.exit) has no live
 * pid, and the evidence lives in lines tagged with the dead pid plus
 * system-pid lines (ActivityManager process death, AndroidRuntime,
 * DEBUG tombstones). So we dump the main + crash buffers without a
 * --pid restriction and filter to lines mentioning the clone's
 * registered pids, its package, the host package, or death markers.
 */
object LogCapture {

    private const val MAX_LINES = 3000
    private const val MAX_CHARS = 512 * 1024

    private val DEATH_MARKERS = listOf(
        "AndroidRuntime", "DEBUG", "tombstone", "signal ", "Fatal signal",
        "Process ", "has died", "Killing ", "lowmemorykiller", "lmkd",
        "am_proc_died", "am_kill", "exit-info", "WIN DEATH"
    )

    /** Returns true when the clone is running. Snapshot is finalized either way. */
    fun finalizeCurrentSession(userId: Int, packageName: String): Boolean {
        val livePids = CloneLog.getLivePids(userId, packageName)
        // User deleted/cleared the current session while the clone is
        // running: do not resurrect it on viewer refresh. The next
        // launch or crash starts a fresh session.
        if (CloneLog.getCurrentSessionFile(userId, packageName) == null) {
            return livePids.isNotEmpty()
        }
        val registeredPids = CloneLog.getRegisteredPids(userId, packageName)
        val captured = captureLogcat(registeredPids, packageName, sessionStartTime(userId, packageName))
        if (captured.isNotBlank()) {
            CloneLog.finalizeSnapshot(userId, packageName, captured)
        }
        return livePids.isNotEmpty()
    }

    /**
     * Session start from the session header ("# start: yyyy-MM-dd
     * HH:mm:ss.SSS"), formatted for logcat -T. Scoping capture to the
     * session window keeps old crashes from earlier sessions out.
     */
    private fun sessionStartTime(userId: Int, packageName: String): String? {
        return try {
            val file = CloneLog.getCurrentSessionFile(userId, packageName) ?: return null
            val header = file.bufferedReader().useLines { lines ->
                lines.take(8).firstOrNull { it.startsWith("# start:") }
            } ?: return null
            val stamp = header.removePrefix("# start:").trim()
            val parsed = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.US)
                .parse(stamp) ?: return null
            // Small slack so process-start lines just before the
            // header timestamp are not clipped.
            val since = java.util.Date(parsed.time - 2000)
            java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS", java.util.Locale.US).format(since)
        } catch (e: Exception) {
            null
        }
    }

    fun captureLogcat(pids: List<Int>, packageName: String, since: String? = null): String {
        val hostPkg = try {
            CloneSpaceCore.getHostPkg()
        } catch (e: Throwable) {
            null
        }
        val pidTokens = pids.map { it.toString() }.toSet()
        val lines = mutableListOf<String>()
        // Main buffer, then crash buffer (native tombstones / FATAL).
        // -T scopes to this session; without it, widened capture pulled
        // in old crashes from hours earlier (998 stale errors).
        val sinceArgs = if (since != null) arrayOf("-T", since) else emptyArray()
        lines += dumpBuffer(arrayOf("logcat", "-d", "-v", "threadtime") + sinceArgs + arrayOf("-t", "8000"))
        lines += dumpBuffer(arrayOf("logcat", "-b", "crash", "-d", "-v", "threadtime") + sinceArgs + arrayOf("-t", "2000"))
        val filtered = lines.filter { line ->
            if (line.startsWith("--------- beginning of")) return@filter false
            // threadtime: "MM-DD HH:MM:SS.mmm  PID  TID L TAG: msg"
            val pidField = line.trim().split(Regex("\\s+")).getOrNull(2)
            pidField in pidTokens ||
                line.contains(packageName) ||
                (hostPkg != null && line.contains(hostPkg)) ||
                DEATH_MARKERS.any { line.contains(it) }
        }
        var result = filtered.takeLast(MAX_LINES).joinToString("\n")
        if (result.length > MAX_CHARS) {
            result = result.substring(result.length - MAX_CHARS)
        }
        return result
    }

    private fun dumpBuffer(command: Array<String>): List<String> {
        return try {
            val process = Runtime.getRuntime().exec(command)
            val text = process.inputStream.bufferedReader().readText()
            process.waitFor()
            text.lineSequence().toList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun formatSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format("%.1f KB", bytes / 1024.0)
        else -> String.format("%.1f MB", bytes / 1024.0 / 1024.0)
    }
}
