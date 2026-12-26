package com.onebitmonochrome.blacksbbox.util

import android.content.Context
import android.util.Log
import com.onebitmonochrome.blacksbbox.data.CloneStore
import top.niunaijun.blackbox.BlackBoxCore
import java.io.File

/**
 * One-tap RAM Boost / Clone Cleaner (Clone App Pro + KongyeSpace utility).
 * Stops all cloned background processes via Mikan's BlackBoxCore.stopPackage
 * and clears safe temporary host cache directories.
 */
object RamBoostHelper {

    private const val TAG = "RamBoostHelper"

    data class BoostResult(
        val stoppedClones: Int,
        val freedCacheKb: Long
    )

    fun boostAll(context: Context): BoostResult {
        var stopped = 0
        val core = runCatching { BlackBoxCore.get() }.getOrNull()
        if (core != null) {
            val allClones = CloneStore.groups().flatMap { CloneStore.groupClones(it.id) }
            for (clone in allClones) {
                try {
                    core.stopPackage(clone.packageName, clone.userId)
                    stopped++
                } catch (e: Exception) {
                    Log.w(TAG, "stopPackage failed for ${clone.packageName}@${clone.userId}: ${e.message}")
                }
            }
        }

        val freedBytes = cleanSafeTempCache(context)
        runCatching { System.gc() }
        return BoostResult(stopped, freedBytes / 1024L)
    }

    private fun cleanSafeTempCache(context: Context): Long {
        var total = 0L
        val sharedLogs = File(context.cacheDir, "shared_logs")
        if (sharedLogs.isDirectory) {
            sharedLogs.listFiles()?.forEach { file ->
                if (file.isFile) {
                    val len = file.length()
                    if (file.delete()) total += len
                }
            }
        }
        return total
    }
}
