package com.onebitmonochrome.blacksbbox.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.StatFs
import com.onebitmonochrome.blacksbbox.data.CloneStore
import com.onebitmonochrome.blacksbbox.view.log.LogAnalyzer
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.core.GmsCore
import top.niunaijun.blackbox.core.env.EngineHealthRegistry
import top.niunaijun.blackbox.fake.frameworks.BLocationManager
import top.niunaijun.blackbox.utils.FileLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Self-check diagnostics report adapted cleanly for SwiftSpace / Mikan engine.
 */
object SelfCheck {

    private val GMS_PACKAGES = listOf(
        GmsCore.GMS_PKG,
        GmsCore.GSF_PKG,
        GmsCore.VENDING_PKG
    )

    fun run(context: Context): String {
        val out = StringBuilder()
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val pm = context.packageManager
        val core = runCatching { BlackBoxCore.get() }.getOrNull()

        out.appendLine("== SwiftSpace Self-Check ==")
        out.appendLine("time: $now")
        out.appendLine("version: ${UpdateChecker.currentVersion(context)}")
        out.appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
        out.appendLine("abis: ${Build.SUPPORTED_ABIS.joinToString()}")
        out.appendLine("memory: ${MemoryManager.getMemoryInfo()}")

        runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            val availMb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024 * 1024)
            val totalMb = (stat.blockCountLong * stat.blockSizeLong) / (1024 * 1024)
            out.appendLine("storage: ${availMb}MB free / ${totalMb}MB total")
        }

        out.appendLine()
        out.appendLine("== Spaces & Clones ==")
        val groups = CloneStore.groups()
        out.appendLine("spaces: ${groups.size}")
        var activeFakeGps = 0
        for (g in groups) {
            val clones = CloneStore.groupClones(g.id)
            out.appendLine("  [${g.name}] clones=${clones.size} gmsPolicy=${g.gmsEnabled}")
            for (c in clones) {
                val pattern = runCatching { BLocationManager.get().getPattern(c.userId, c.packageName) }.getOrDefault(0)
                val locked = AppLockManager.isCloneLocked(context, c.key)
                if (pattern != BLocationManager.CLOSE_MODE) activeFakeGps++
                out.appendLine("    - ${c.label ?: c.packageName} (u${c.userId}, ${c.packageName}) gps=${if (pattern != 0) "ON" else "off"} lock=$locked")
            }
        }
        out.appendLine("active fake GPS clones: $activeFakeGps")
        out.appendLine("saved favorite locations: ${LocationFavoritesStore.getAll(context).size}")
        out.appendLine("host app lock: ${AppLockManager.isEnabled(context)} (biometric=${AppLockManager.isBiometricEnabled(context)})")

        out.appendLine()
        out.appendLine("== Host GMS Environment ==")
        out.appendLine("engine isSupportGms: ${runCatching { core?.isSupportGms }.getOrNull()}")
        for (pkg in GMS_PACKAGES) {
            val line = try {
                val pi = pm.getPackageInfo(pkg, 0)
                "$pkg: installed (${pi.versionName})"
            } catch (_: PackageManager.NameNotFoundException) {
                "$pkg: not present on host"
            } catch (e: Exception) {
                "$pkg: error ${e.message}"
            }
            out.appendLine("  $line")
        }

        out.appendLine()
        out.appendLine("== Engine Hook Health ==")
        out.appendLine(EngineHealthRegistry.toDiagnosticReport().prependIndent("  "))

        out.appendLine()
        out.appendLine("== Recent Engine & Logcat Findings ==")
        val combined = StringBuilder()
        val logFiles = runCatching {
            FileLog.getLogDir(context).listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
        }.getOrDefault(emptyList())
        if (logFiles.isEmpty()) {
            out.appendLine("engine files: none recorded yet")
        } else {
            val newest = logFiles.first()
            val text = runCatching { newest.readText().takeLast(60_000) }.getOrDefault("")
            out.appendLine("latest log: ${newest.name} (${newest.length() / 1024}KB)")
            combined.appendLine(text)
        }
        runCatching {
            val process = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "500", "-v", "threadtime"))
            combined.appendLine(process.inputStream.bufferedReader().use { it.readText() })
        }
        out.appendLine(LogAnalyzer.summarizeText(combined.toString()).prependIndent("  "))

        out.appendLine()
        out.appendLine("== End ==")
        return out.toString()
    }
}
