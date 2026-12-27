package com.onebitmonochrome.blacksbbox.autotest

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.StatFs
import com.onebitmonochrome.blacksbbox.util.GuestCrashJournal
import com.onebitmonochrome.blacksbbox.util.MemoryManager
import com.onebitmonochrome.blacksbbox.util.UpdateChecker
import com.onebitmonochrome.blacksbbox.view.log.LogAnalyzer
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.core.GmsCore
import top.niunaijun.blackbox.core.env.EngineHealthRegistry
import top.niunaijun.blackbox.utils.FileLog
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates the comprehensive plain-text Auto-Test master report and packages
 * report + screenshots + engine logs + crash journal into a shareable ZIP bundle.
 */
object AutoTestReportBuilder {

    fun buildReportText(
        context: Context,
        config: AutoTestConfig,
        startedAtMs: Long,
        finishedAtMs: Long,
        cancelled: Boolean,
        checks: List<CheckResult>,
        appReports: List<AppLaunchReport>,
        allCapturedLogcat: String,
        liveLog: List<String>
    ): String {
        val out = StringBuilder()
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val durationSec = ((finishedAtMs - startedAtMs).coerceAtLeast(0L)) / 1000.0
        val pass = checks.count { it.status == CheckStatus.PASS }
        val warn = checks.count { it.status == CheckStatus.WARN }
        val fail = checks.count { it.status == CheckStatus.FAIL }
        val skip = checks.count { it.status == CheckStatus.SKIP }
        val totalScored = pass + warn + fail
        val score = if (totalScored == 0) 0 else ((pass * 100.0 + warn * 50.0) / totalScored).toInt()
        val shotCount = appReports.count { it.screen.captured }

        out.appendLine("====================================================")
        out.appendLine("      SWIFTSPACE AUTONOMOUS FULL-APP QA REPORT      ")
        out.appendLine("====================================================")
        out.appendLine("started:      ${df.format(Date(startedAtMs))}")
        out.appendLine("finished:     ${df.format(Date(finishedAtMs))}")
        out.appendLine("duration:     ${String.format(Locale.US, "%.1fs", durationSec)}")
        out.appendLine("status:       ${if (cancelled) "CANCELLED BY USER" else "COMPLETED"}")
        out.appendLine("mode:         ${config.mode.label}")
        out.appendLine("options:      screenshots=${config.captureScreenshots}, gmsCycle=${config.testGmsCycle}, autoClean=${config.autoCleanTempClones}")
        out.appendLine("scorecard:    SCORE=$score% | PASS=$pass | WARN=$warn | FAIL=$fail | SKIP=$skip")
        out.appendLine("apps tested:  ${appReports.size} (screenshots captured: $shotCount)")
        out.appendLine()

        out.appendLine("== 1. DEVICE & ENGINE ENVIRONMENT ==")
        out.appendLine("app version:  ${UpdateChecker.currentVersion(context)}")
        out.appendLine("device:       ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
        out.appendLine("abis:         ${Build.SUPPORTED_ABIS.joinToString()}")
        out.appendLine("memory:       ${MemoryManager.getMemoryInfo()}")
        runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            val availMb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024 * 1024)
            val totalMb = (stat.blockCountLong * stat.blockSizeLong) / (1024 * 1024)
            out.appendLine("storage:      ${availMb}MB free / ${totalMb}MB total")
        }
        val pm = context.packageManager
        val core = runCatching { BlackBoxCore.get() }.getOrNull()
        out.appendLine("isSupportGms: ${runCatching { core?.isSupportGms }.getOrNull()}")
        for (pkg in listOf(GmsCore.GMS_PKG, GmsCore.GSF_PKG, GmsCore.VENDING_PKG)) {
            val info = try {
                val pi = pm.getPackageInfo(pkg, 0)
                "installed (${pi.versionName})"
            } catch (_: PackageManager.NameNotFoundException) {
                "NOT INSTALLED"
            } catch (e: Exception) {
                "error: ${e.message}"
            }
            out.appendLine("  host $pkg: $info")
        }
        out.appendLine("engine hooks:")
        out.appendLine(EngineHealthRegistry.toDiagnosticReport().prependIndent("  "))
        out.appendLine()

        out.appendLine("== 2. STAGE CHECK RESULTS (${checks.size} CHECKS) ==")
        val byStage = checks.groupBy { it.stage }
        for ((stage, list) in byStage) {
            out.appendLine("[$stage]")
            for (c in list) {
                out.appendLine("  [${c.status.badge}] ${c.name} (${c.durationMs}ms) -> ${c.detail}")
            }
        }
        out.appendLine()

        out.appendLine("== 3. PER-APP LIVE LAUNCH & CAPTURE MATRIX (${appReports.size} APPS) ==")
        if (appReports.isEmpty()) {
            out.appendLine("  (No apps were launched during this run.)")
        } else {
            appReports.forEachIndexed { idx, app ->
                val tag = if (app.isTempClone) "AUTO-CLONED" else "EXISTING"
                out.appendLine("--- #${idx + 1} [${app.status.badge}] ${app.label} (${app.packageName}) ---")
                out.appendLine("  type:       $tag | userId=u${app.userId} | ver=${app.versionName} | splits=${app.splitCount}")
                if (app.cloneDurationMs != null) {
                    out.appendLine("  clone time: ${app.cloneDurationMs}ms")
                }
                out.appendLine("  gms:        installed=${app.gmsInstalled} (${app.gmsCoreFlags})")
                out.appendLine(
                    "  launch:     launchOk=${app.launchReturned} | survived=${app.survivedDwell} " +
                        "(${app.dwellObservedMs}ms) | pids=${app.detectedPids} | peakRAM=${String.format(Locale.US, "%.1fMB", app.peakPssMb)}"
                )
                out.appendLine("  stop:       cleanStop=${app.stopVerified}")
                out.appendLine(
                    "  screen:     ${app.screen.verdict}" +
                        if (app.screen.captured) {
                            " (${app.screen.width}x${app.screen.height}, luma=${app.screen.avgLuma}, var=${String.format(Locale.US, "%.1f", app.screen.variance)}, file=${app.screen.file?.name})"
                        } else ""
                )
                out.appendLine("  verdict:    ${app.summary}")
                if (app.errorHighlights.isNotEmpty()) {
                    out.appendLine("  findings:")
                    app.errorHighlights.forEach { out.appendLine("    * $it") }
                }
                if (app.rawErrorLines.isNotEmpty()) {
                    out.appendLine("  error trace excerpt:")
                    app.rawErrorLines.take(12).forEach { out.appendLine("    | $it") }
                }
            }
        }
        out.appendLine()

        out.appendLine("== 4. DEDUPLICATED ENGINE & LOGCAT ERROR DIGEST ==")
        val combined = StringBuilder()
        combined.appendLine(allCapturedLogcat)
        runCatching {
            val logFiles = FileLog.getLogDir(context).listFiles()
                ?.sortedByDescending { it.lastModified() }
                ?.take(3)
                .orEmpty()
            for (f in logFiles) {
                combined.appendLine(f.readText().takeLast(30_000))
            }
        }
        out.appendLine(LogAnalyzer.summarizeText(combined.toString()).prependIndent("  "))
        out.appendLine()

        val issues = checks.filter { it.status == CheckStatus.FAIL || it.status == CheckStatus.WARN }
        val appIssues = appReports.filter { it.status == CheckStatus.FAIL || it.status == CheckStatus.WARN }
        out.appendLine("== 5. PRIORITY FIX LIST (${issues.size} CHECK ISSUES, ${appIssues.size} APP ISSUES) ==")
        if (issues.isEmpty() && appIssues.isEmpty()) {
            out.appendLine("  ALL CHECKS PASSED WITH ZERO FAILURES OR WARNINGS!")
        } else {
            issues.forEach { c ->
                out.appendLine("  [${c.status.badge}] (${c.stage}) ${c.name}: ${c.detail}")
            }
            appIssues.forEach { a ->
                val topErr = a.errorHighlights.firstOrNull() ?: a.summary
                out.appendLine("  [${a.status.badge}] (App: ${a.packageName}) $topErr")
            }
        }
        out.appendLine()

        out.appendLine("== 6. EXECUTION TIMELINE (LAST 80 EVENTS) ==")
        liveLog.takeLast(80).forEach { out.appendLine("  $it") }
        out.appendLine("====================== END REPORT ======================")
        return out.toString()
    }

    fun writeReportAndZip(
        context: Context,
        sessionDir: File,
        stamp: String,
        reportText: String,
        appReports: List<AppLaunchReport>,
        liveLog: List<String>
    ): Pair<File, File?> {
        val sharedDir = File(context.cacheDir, "shared_logs").apply { mkdirs() }
        val reportFile = File(sharedDir, "SwiftSpace_AutoTest_$stamp.txt")
        reportFile.writeText(reportText)

        val zipFile = File(sharedDir, "SwiftSpace_AutoTest_$stamp.zip")
        val zipOk = runCatching {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
                // 1. Master report
                addBytesEntry(zos, "report.txt", reportText.toByteArray(Charsets.UTF_8))

                // 2. Timeline log
                addBytesEntry(zos, "session_timeline.log", liveLog.joinToString("\n").toByteArray(Charsets.UTF_8))

                // 3. Captured screenshots
                appReports.forEachIndexed { idx, app ->
                    val shot = app.screen.file
                    if (shot != null && shot.exists() && shot.length() > 0L) {
                        val safePkg = app.packageName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                        val name = String.format(
                            Locale.US,
                            "screenshots/%02d_%s_%s.jpg",
                            idx + 1,
                            safePkg,
                            app.status.badge
                        )
                        addFileEntry(zos, name, shot)
                    }
                }

                // 4. GuestCrashJournal
                val crashes = runCatching { GuestCrashJournal.exportText(context, redact = true) }.getOrDefault("")
                if (crashes.isNotBlank()) {
                    addBytesEntry(zos, "guest_crashes.txt", crashes.toByteArray(Charsets.UTF_8))
                }

                // 5. Latest 3 engine logs (capped to 150KB each to keep ZIP fast & lightweight)
                val logFiles = runCatching {
                    FileLog.getLogDir(context).listFiles()
                        ?.filter { it.isFile }
                        ?.sortedByDescending { it.lastModified() }
                        ?.take(3)
                        .orEmpty()
                }.getOrDefault(emptyList())
                for (lf in logFiles) {
                    val text = runCatching { lf.readText().takeLast(150_000) }.getOrDefault("")
                    if (text.isNotEmpty()) {
                        addBytesEntry(zos, "engine_logs/${lf.name}", text.toByteArray(Charsets.UTF_8))
                    }
                }
            }
            true
        }.getOrDefault(false)

        // Clean temporary raw session folder once zipped (reportFile & zipFile stay in shared_logs)
        runCatching { sessionDir.deleteRecursively() }

        return reportFile to (if (zipOk && zipFile.exists()) zipFile else null)
    }

    private fun addBytesEntry(zos: ZipOutputStream, entryName: String, bytes: ByteArray) {
        zos.putNextEntry(ZipEntry(entryName))
        zos.write(bytes)
        zos.closeEntry()
    }

    private fun addFileEntry(zos: ZipOutputStream, entryName: String, file: File) {
        zos.putNextEntry(ZipEntry(entryName))
        FileInputStream(file).use { fis -> fis.copyTo(zos) }
        zos.closeEntry()
    }
}
