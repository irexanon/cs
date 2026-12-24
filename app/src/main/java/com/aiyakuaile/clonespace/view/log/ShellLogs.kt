package com.aiyakuaile.clonespace.view.log

import android.content.Context
import android.net.Uri
import com.aiyakuaile.clonespace.engine.core.log.CloneLog

/**
 * Host-side reader for a shell clone's logs via its ShellLogProvider.
 * A shell is its own uid; its clone + in-shell GMS sessions live in
 * the shell's private directory and were unreachable from the host.
 * Sessions from the target package and the GMS core are merged,
 * newest first; each row's file name is prefixed with its package
 * ("<pkg>/<file>") so detail/delete route back correctly.
 */
object ShellLogs {

    private val GMS_PACKAGES = listOf(
        "com.google.android.gms", "com.google.android.gsf", "com.android.vending"
    )

    private fun authority(shellPackage: String) = "$shellPackage.clonespace.logs"

    /**
     * Non-waking shell-alive probe: the hidden
     * acquireExistingProvider(Uri) only returns a provider this
     * process already holds a reference to, unlike query() which
     * would start the shell process just to ask (and then the
     * answer would always be "running"). It is @hide and absent
     * from the SDK stub, so reflect it; release the reference
     * afterwards. Note this reads the host's provider cache, so
     * a shell the host has not talked to since host start reads
     * as not running even if it is up in the background.
     */
    fun isShellProcessAlive(context: Context, shellPackage: String): Boolean =
        try {
            val resolver = context.contentResolver
            val provider = android.content.ContentResolver::class.java
                .getMethod("acquireExistingProvider", Uri::class.java)
                .invoke(
                    resolver,
                    Uri.parse("content://${authority(shellPackage)}")
                )
            if (provider == null) {
                false
            } else {
                try {
                    android.content.ContentResolver::class.java.methods
                        .firstOrNull {
                            it.name == "releaseProvider" &&
                                it.parameterTypes.size == 1
                        }?.invoke(resolver, provider)
                } catch (e: Exception) {
                    // Reference leak only; the probe result stands.
                }
                true
            }
        } catch (e: Exception) {
            false
        }

    fun available(context: Context, shellPackage: String): Boolean = try {
        context.contentResolver.query(
            Uri.parse("content://${authority(shellPackage)}/sessions/probe"),
            null, null, null, null
        )?.use { true } ?: false
    } catch (e: Exception) {
        false
    }

    fun listSessions(
        context: Context, shellPackage: String, origPackage: String
    ): List<CloneLog.SessionInfo> {
        val packages = (listOf(origPackage) + GMS_PACKAGES).distinct()
        val rows = mutableListOf<CloneLog.SessionInfo>()
        for (pkg in packages) {
            try {
                context.contentResolver.query(
                    Uri.parse("content://${authority(shellPackage)}/sessions/$pkg"),
                    null, null, null, null
                )?.use { c ->
                    while (c.moveToNext()) {
                        rows += CloneLog.sessionInfo(
                            "$pkg/${c.getString(1)}",
                            c.getLong(2), c.getLong(3),
                            c.getInt(4) == 1, c.getInt(5) == 1
                        )
                    }
                }
            } catch (e: Exception) {
                // Old shell without the provider: empty list, caller
                // shows the update hint instead of a blank page.
            }
        }
        return rows.sortedByDescending { it.startTimeMillis }
    }

    fun readSession(
        context: Context, shellPackage: String, prefixedFileName: String
    ): String {
        val uri = Uri.parse(
            "content://${authority(shellPackage)}/session/$prefixedFileName"
        )
        return try {
            context.contentResolver.openInputStream(uri)?.bufferedReader()
                ?.use { it.readText() } ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    /** Session count + bytes across this shell's clone/GMS logs. */
    fun stats(
        context: Context, shellPackage: String, origPackage: String
    ): CloneLog.LogStats {
        val sessions = listSessions(context, shellPackage, origPackage)
        return CloneLog.logStats(
            sessions.sumOf { it.sizeBytes }, sessions.size,
            sessions.map { it.fileName.substringBefore('/') }.distinct().size
        )
    }

    /** Wipe every log inside the shell; old shells without the
     *  clear endpoint fall back to deleting listed sessions. */
    fun clearAll(
        context: Context, shellPackage: String, origPackage: String
    ): Int {
        try {
            val cleared = context.contentResolver.delete(
                Uri.parse("content://${authority(shellPackage)}/clear"),
                null, null
            )
            if (cleared > 0) return cleared
            // Zero can mean already empty or an old shell whose
            // provider rejected the path; verify via listing.
            if (listSessions(context, shellPackage, origPackage).isEmpty()) return 0
        } catch (e: Exception) {
            // Old shell: fall through to per-session delete.
        }
        var deleted = 0
        for (session in listSessions(context, shellPackage, origPackage)) {
            if (deleteSession(context, shellPackage, session.fileName)) deleted++
        }
        return deleted
    }

    fun deleteSession(
        context: Context, shellPackage: String, prefixedFileName: String
    ): Boolean = try {
        context.contentResolver.delete(
            Uri.parse("content://${authority(shellPackage)}/session/$prefixedFileName"),
            null, null
        ) > 0
    } catch (e: Exception) {
        false
    }
}
