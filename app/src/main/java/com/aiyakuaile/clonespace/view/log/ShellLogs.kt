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
