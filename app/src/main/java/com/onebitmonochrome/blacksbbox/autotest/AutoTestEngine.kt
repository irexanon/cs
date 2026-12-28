package com.onebitmonochrome.blacksbbox.autotest

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import com.onebitmonochrome.blacksbbox.data.CloneStore
import com.onebitmonochrome.blacksbbox.data.GmsRepository
import com.onebitmonochrome.blacksbbox.util.AppLockManager
import com.onebitmonochrome.blacksbbox.util.CloneCustomization
import com.onebitmonochrome.blacksbbox.util.GuestCrashJournal
import com.onebitmonochrome.blacksbbox.util.IsolationPolicyStore
import com.onebitmonochrome.blacksbbox.util.LocationFavoritesStore
import com.onebitmonochrome.blacksbbox.util.LocationMotionPrefs
import com.onebitmonochrome.blacksbbox.view.log.LogAnalyzer
import org.json.JSONObject
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.core.GmsCore
import top.niunaijun.blackbox.entity.location.BLocation
import top.niunaijun.blackbox.fake.frameworks.BLocationManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * High-speed autonomous whole-app QA engine for SwiftSpace.
 *
 * Tests EVERY installed user app on the phone (in ALL_APPS mode) using storage-safe rolling
 * waves (clone wave -> GMS apply -> fast adaptive launch + screenshot + logcat/crash/RAM capture ->
 * auto-return & force-stop -> wave cleanup) PLUS tests every SwiftSpace subsystem end-to-end.
 */
class AutoTestEngine(
    private val context: Context,
    private val config: AutoTestConfig,
    private val screenCapturer: AutoTestScreenCapturer?,
    private val bringHomeCallback: () -> Unit,
    private val onProgress: (AutoTestProgress) -> Unit
) {
    private val TAG = "AutoTestEngine"
    private val appContext = context.applicationContext
    private val cancelled = AtomicBoolean(false)
    private val watchdogPool = Executors.newCachedThreadPool()

    private val checks = mutableListOf<CheckResult>()
    private val appReports = mutableListOf<AppLaunchReport>()
    private val liveLog = mutableListOf<String>()
    private val allLogcat = StringBuilder()

    // Active temporary clones created by the current wave (cleaned after each wave AND in finally)
    private data class TempClone(
        val userId: Int,
        val packageName: String,
        val label: String,
        val cloneDurationMs: Long
    )
    private val activeTempClones = mutableListOf<TempClone>()

    private val startedAtMs = System.currentTimeMillis()
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val logcatTimeFmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    private var currentStage = "Initializing"
    private var currentStep = "Preparing autonomous QA runner"
    private var currentPercent = 0
    private var totalAppsPlanned = 0
    private var appsDone = 0
    private var gmsCycleTested = false

    private val priorityPackages = listOf(
        "com.snapchat.android",
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.instagram.android",
        "org.telegram.messenger",
        "com.vkontakte.android",
        "com.facebook.orca",
        "com.facebook.katana",
        "com.discord",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.spotify.music",
        "com.reddit.frontpage"
    )

    fun cancel() {
        cancelled.set(true)
        log("STOP requested — finishing current step and cleaning up...")
    }

    fun run(): AutoTestProgress {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(startedAtMs))
        val sessionDir = File(appContext.cacheDir, "autotest_tmp_$stamp").apply { mkdirs() }
        val originalGmsPolicy = CloneStore.currentGroup().gmsEnabled

        try {
            // ==================== STAGE 1: ENVIRONMENT, PERMISSIONS & STORE AUDIT ====================
            updateStage("Stage 1/4: System & Engine Audit", "Checking binder, permissions, host GMS & store", 4)
            runEnvironmentAudit()

            if (!cancelled.get()) {
                val existingClones = snapshotRealUserClones()
                val existingToTest = existingClones
                    .sortedBy { c -> priorityPackages.indexOf(c.packageName).let { if (it >= 0) it else 999 } }
                    .take(config.mode.maxExistingLaunches)

                val candidateApps = if (config.mode.maxNewClones > 0) {
                    pickCandidateHostApps(existingClones.map { it.packageName }.toSet(), config.mode.maxNewClones)
                } else {
                    emptyList()
                }

                totalAppsPlanned = existingToTest.size + candidateApps.size
                log("Plan: ${existingToTest.size} existing clone(s) + ${candidateApps.size} phone app(s) = $totalAppsPlanned total app(s)")

                // ==================== STAGE 2: TEST ALL EXISTING USER CLONES ====================
                if (existingToTest.isNotEmpty() && !cancelled.get()) {
                    updateStage("Stage 2/4: Existing Clones Sweep", "Launching & capturing ${existingToTest.size} existing clone(s)", 10)
                    runExistingClonesSweep(sessionDir, existingToTest)
                }

                // ==================== STAGE 3: ALL-APPS ROLLING WAVES (CLONE -> GMS -> LAUNCH -> CLEAN) ====================
                if (candidateApps.isNotEmpty() && !cancelled.get()) {
                    val waves = candidateApps.chunked(config.waveSize.coerceAtLeast(1))
                    log("Running ${candidateApps.size} phone app(s) across ${waves.size} storage-safe wave(s) of ${config.waveSize}")
                    waves.forEachIndexed { waveIdx, waveApps ->
                        if (cancelled.get()) return@forEachIndexed
                        runAppWave(sessionDir, waveIdx + 1, waves.size, waveApps)
                    }
                } else if (config.mode.maxNewClones == 0) {
                    addCheck("Stage 3: Auto-Clone Waves", "Auto-clone phone apps", CheckStatus.SKIP, 0L, "Existing Only mode")
                }

                // If GMS cycle wasn't exercised yet (e.g. Existing Only mode), run it now
                if (config.testGmsCycle && !gmsCycleTested && !cancelled.get()) {
                    runGmsStressChecks(targetUserId = existingToTest.firstOrNull()?.userId, isTempTarget = false)
                }

                // ==================== STAGE 4: ALL SWIFTSPACE SUBSYSTEMS AUDIT ====================
                if (!cancelled.get()) {
                    updateStage("Stage 4/4: All Subsystems Audit", "Testing Fake GPS, Favorites, Badges, Lock, Isolation, Backup & RAM", 90)
                    runAllSubsystemChecks()
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Unexpected AutoTest error", t)
            addCheck("Runner", "Unhandled engine exception", CheckStatus.FAIL, 0L, "${t.javaClass.simpleName}: ${t.message}")
        } finally {
            updateStage("Cleanup & Report", "Cleaning any remaining temp clones & building report", 95)
            cleanupActiveWaveClones(recordCheck = activeTempClones.isNotEmpty())
            if (originalGmsPolicy != null) {
                runCatching { CloneStore.setGroupGms(CloneStore.currentGroup().id, originalGmsPolicy) }
            }
            runCatching { bringHomeCallback() }
            runCatching { watchdogPool.shutdownNow() }
        }

        val finishedAtMs = System.currentTimeMillis()
        val reportText = AutoTestReportBuilder.buildReportText(
            context = appContext,
            config = config,
            startedAtMs = startedAtMs,
            finishedAtMs = finishedAtMs,
            cancelled = cancelled.get(),
            checks = checks.toList(),
            appReports = appReports.toList(),
            allCapturedLogcat = allLogcat.toString(),
            liveLog = liveLog.toList()
        )
        val (reportFile, zipFile) = AutoTestReportBuilder.writeReportAndZip(
            context = appContext,
            sessionDir = sessionDir,
            stamp = stamp,
            reportText = reportText,
            appReports = appReports.toList(),
            liveLog = liveLog.toList()
        )

        val finalState = AutoTestProgress(
            running = false,
            cancelled = cancelled.get(),
            completed = true,
            stageTitle = if (cancelled.get()) "Auto-Test Stopped" else "Auto-Test Complete",
            stepDetail = "Tested ${appReports.size} app(s) · Saved ${reportFile.name}",
            percent = 100,
            appsCompleted = appsDone,
            appsTotal = totalAppsPlanned,
            startedAtMs = startedAtMs,
            finishedAtMs = finishedAtMs,
            liveLog = liveLog.toList(),
            checks = checks.toList(),
            appReports = appReports.toList(),
            reportText = reportText,
            reportFile = reportFile,
            zipFile = zipFile,
            screenshotCount = appReports.count { it.screen.captured }
        )
        onProgress(finalState)
        return finalState
    }

    // =========================================================================
    // STAGE 1: ENVIRONMENT, PERMISSIONS & CLONESTORE AUDIT
    // =========================================================================
    private fun runEnvironmentAudit() {
        val stage = "Stage 1: Environment"
        val core = runCatching { BlackBoxCore.get() }.getOrNull()

        val t0 = SystemClock.elapsedRealtime()
        val servicesOk = runWithTimeout(8_000L) { core?.areServicesAvailable() == true } ?: false
        addCheck(
            stage,
            "Engine Binder Services",
            if (servicesOk) CheckStatus.PASS else CheckStatus.FAIL,
            SystemClock.elapsedRealtime() - t0,
            if (servicesOk) "BlackBoxCore services responsive" else "Services unavailable/timeout"
        )

        val t1 = SystemClock.elapsedRealtime()
        val freeMb = runCatching {
            val stat = StatFs(appContext.filesDir.absolutePath)
            (stat.availableBlocksLong * stat.blockSizeLong) / (1024 * 1024)
        }.getOrDefault(-1L)
        addCheck(
            stage,
            "Storage Headroom",
            when {
                freeMb < 0 -> CheckStatus.WARN
                freeMb < 500 -> CheckStatus.FAIL
                freeMb < 1500 -> CheckStatus.WARN
                else -> CheckStatus.PASS
            },
            SystemClock.elapsedRealtime() - t1,
            "${freeMb}MB free"
        )

        val t2 = SystemClock.elapsedRealtime()
        val overlayOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(appContext)
        val batteryExempt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isIgnoringBatteryOptimizations(appContext.packageName) == true
        } else true
        val fullFiles = runCatching { core?.hasFullFileAccess() == true }.getOrDefault(false)
        addCheck(
            stage,
            "Host Permissions Audit",
            if (overlayOk && batteryExempt) CheckStatus.PASS else CheckStatus.WARN,
            SystemClock.elapsedRealtime() - t2,
            "overlay=$overlayOk, batteryUnrestricted=$batteryExempt, allFiles=$fullFiles"
        )

        val t3 = SystemClock.elapsedRealtime()
        val pm = appContext.packageManager
        val missingGms = listOf(GmsCore.GMS_PKG, GmsCore.GSF_PKG, GmsCore.VENDING_PKG).filter { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) }.isFailure
        }
        val supportGms = runCatching { core?.isSupportGms == true }.getOrDefault(false)
        addCheck(
            stage,
            "Host GMS Readiness",
            if (supportGms && missingGms.isEmpty()) CheckStatus.PASS else CheckStatus.WARN,
            SystemClock.elapsedRealtime() - t3,
            if (missingGms.isEmpty()) "isSupportGms=$supportGms, gms/gsf/vending present" else "Missing: $missingGms"
        )

        val t4 = SystemClock.elapsedRealtime()
        val groups = CloneStore.groups()
        val groupClones = groups.flatMap { CloneStore.groupClones(it.id) }
        val dupCount = groupClones.size - groupClones.map { it.key }.toSet().size
        val liveUsers = runCatching { core?.users?.map { it.id }?.toSet() }.getOrNull().orEmpty()
        val ghostCount = groupClones.count { it.userId !in liveUsers }
        addCheck(
            stage,
            "CloneStore Single-Space & Integrity",
            when {
                groups.size != 1 || dupCount > 0 -> CheckStatus.FAIL
                ghostCount > 0 -> CheckStatus.WARN
                else -> CheckStatus.PASS
            },
            SystemClock.elapsedRealtime() - t4,
            "spaces=${groups.size}, clones=${groupClones.size}, duplicates=$dupCount, ghostUsers=$ghostCount"
        )

        val capStatus = when {
            !config.captureScreenshots -> CheckStatus.SKIP
            screenCapturer?.isReady() == true -> CheckStatus.PASS
            else -> CheckStatus.WARN
        }
        addCheck(
            stage,
            "Screen Capture Pipeline",
            capStatus,
            0L,
            when (capStatus) {
                CheckStatus.PASS -> "MediaProjection active (adaptive render detection)"
                CheckStatus.SKIP -> "Disabled by user"
                else -> "Permission declined — telemetry-only fallback"
            }
        )
    }

    // =========================================================================
    // STAGE 2: EXISTING CLONES SWEEP
    // =========================================================================
    private fun runExistingClonesSweep(sessionDir: File, existing: List<CloneStore.Clone>) {
        val core = BlackBoxCore.get()
        val pm = appContext.packageManager
        for (ec in existing) {
            if (cancelled.get()) break
            val label = ec.label ?: runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(ec.packageName, 0)).toString()
            }.getOrDefault(ec.packageName)
            updateAppProgress("Existing: $label")
            val report = testSingleAppLaunch(
                core = core,
                sessionDir = sessionDir,
                index = appReports.size + 1,
                userId = ec.userId,
                packageName = ec.packageName,
                label = label,
                isTempClone = false,
                cloneDurationMs = null
            )
            recordAppReport(report)
            if (!cancelled.get()) Thread.sleep(500L)
        }
    }

    // =========================================================================
    // STAGE 3: ROLLING ALL-APPS WAVES (CLONE -> GMS -> LAUNCH -> WAVE CLEANUP)
    // =========================================================================
    private fun runAppWave(sessionDir: File, waveNum: Int, totalWaves: Int, waveApps: List<ApplicationInfo>) {
        val core = BlackBoxCore.get()
        val pm = appContext.packageManager
        val group = CloneStore.currentGroup()

        updateStage(
            "Stage 3/4: Wave $waveNum/$totalWaves (${waveApps.size} apps)",
            "Batch-cloning ${waveApps.size} app(s)...",
            appPercent()
        )

        val waveClones = mutableListOf<TempClone>()
        for (ai in waveApps) {
            if (cancelled.get()) break
            val label = runCatching { ai.loadLabel(pm).toString() }.getOrDefault(ai.packageName)
            updateStep("Wave $waveNum/$totalWaves · Cloning $label", appPercent())
            val usedIds = runCatching { core.users.map { it.id } }.getOrDefault(emptyList())
            val userId = CloneStore.allocateUserId(usedIds)
            val t0 = SystemClock.elapsedRealtime()
            val result = runWithTimeout(40_000L) { core.installPackageAsUser(ai.packageName, userId) }
            val elapsed = SystemClock.elapsedRealtime() - t0
            val ok = result != null && result.success &&
                runCatching { core.isInstalled(ai.packageName, userId) }.getOrDefault(false)

            if (ok) {
                CloneStore.addClone(userId, ai.packageName, label, group.id)
                val tc = TempClone(userId, ai.packageName, label, elapsed)
                waveClones.add(tc)
                activeTempClones.add(tc)
                val splits = ai.splitSourceDirs?.size ?: 0
                addCheck(
                    "Stage 3: Auto-Clone",
                    "Clone $label",
                    if (elapsed > 15_000L) CheckStatus.WARN else CheckStatus.PASS,
                    elapsed,
                    "pkg=${ai.packageName}, u$userId, splits=$splits"
                )
            } else {
                runCatching { core.deleteUser(userId) }
                appsDone++
                addCheck(
                    "Stage 3: Auto-Clone",
                    "Clone $label",
                    CheckStatus.FAIL,
                    elapsed,
                    "pkg=${ai.packageName}, err=${result?.msg ?: "timeout/null"}"
                )
            }
        }

        if (waveClones.isEmpty() || cancelled.get()) return

        // Apply GMS to wave clones (and run full GMS deadlock + toggle cycle on Wave 1)
        if (config.testGmsCycle && core.isSupportGms) {
            if (!gmsCycleTested) {
                runGmsStressChecks(targetUserId = waveClones.first().userId, isTempTarget = true)
            }
            for (tc in waveClones) {
                if (cancelled.get()) break
                if (!runCatching { core.isInstallGms(tc.userId) }.getOrDefault(false)) {
                    updateStep("Wave $waveNum/$totalWaves · GMS -> ${tc.label}", appPercent())
                    runWithTimeout(25_000L) { core.installGms(tc.userId) }
                }
            }
        }

        // Launch, capture screenshot + logcat + RAM, auto-return & stop each app in wave
        for (tc in waveClones) {
            if (cancelled.get()) break
            updateAppProgress("Wave $waveNum/$totalWaves · ${tc.label}")
            val report = testSingleAppLaunch(
                core = core,
                sessionDir = sessionDir,
                index = appReports.size + 1,
                userId = tc.userId,
                packageName = tc.packageName,
                label = tc.label,
                isTempClone = true,
                cloneDurationMs = tc.cloneDurationMs
            )
            recordAppReport(report)
            if (!cancelled.get()) Thread.sleep(450L)
        }

        // Storage-safe rolling cleanup: free this wave's temp clones before starting next wave
        if (config.autoCleanTempClones) {
            updateStep("Wave $waveNum/$totalWaves · Cleaning ${waveClones.size} temp clone(s)", appPercent())
            cleanupActiveWaveClones(recordCheck = false)
        }
    }

    // =========================================================================
    // GMS ENGINE STRESS, ACCURACY, ANTI-DEADLOCK & TOGGLE CYCLE
    // =========================================================================
    private fun runGmsStressChecks(targetUserId: Int?, isTempTarget: Boolean) {
        gmsCycleTested = true
        val stage = "GMS Engine"
        val core = BlackBoxCore.get()

        val t0 = SystemClock.elapsedRealtime()
        val realClones = snapshotRealUserClones()
        val expectedUniqueUsers = realClones.map { it.userId }.toSet().size
        val beans = runWithTimeout(10_000L) { GmsRepository.list() }
        val bean = beans?.firstOrNull()
        val countOk = bean != null && bean.total == expectedUniqueUsers
        addCheck(
            stage,
            "GMS Clone Count Accuracy",
            if (countOk) CheckStatus.PASS else CheckStatus.FAIL,
            SystemClock.elapsedRealtime() - t0,
            "reported=${bean?.installed}/${bean?.total}, actualUniqueUsers=$expectedUniqueUsers"
        )

        if (!core.isSupportGms || targetUserId == null) return

        updateStep("Testing GMS core install + concurrent UI snapshot", appPercent())
        val t1 = SystemClock.elapsedRealtime()
        val concurrentReadMs = AtomicLong(-1L)
        val readerFuture = watchdogPool.submit {
            Thread.sleep(200)
            val r0 = SystemClock.elapsedRealtime()
            runCatching { GmsRepository.list() }
            concurrentReadMs.set(SystemClock.elapsedRealtime() - r0)
        }
        val installRes = runWithTimeout(35_000L) { core.installGms(targetUserId) }
        val installMs = SystemClock.elapsedRealtime() - t1
        runCatching { readerFuture.get(8, TimeUnit.SECONDS) }

        val hasGms = runCatching { core.isInstalled(GmsCore.GMS_PKG, targetUserId) }.getOrDefault(false)
        val hasGsf = runCatching { core.isInstalled(GmsCore.GSF_PKG, targetUserId) }.getOrDefault(false)
        val hasVending = runCatching { core.isInstalled(GmsCore.VENDING_PKG, targetUserId) }.getOrDefault(false)
        val coreFlag = runCatching { core.isInstallGms(targetUserId) }.getOrDefault(false)

        addCheck(
            stage,
            "GMS Core Install (u$targetUserId)",
            when {
                installRes == null || !installRes.success || !coreFlag || !hasGms || !hasGsf -> CheckStatus.FAIL
                installMs > 12_000L -> CheckStatus.WARN
                else -> CheckStatus.PASS
            },
            installMs,
            "ok=${installRes?.success}, gms=$hasGms, gsf=$hasGsf, vending=$hasVending"
        )

        val cMs = concurrentReadMs.get()
        addCheck(
            stage,
            "GMS Anti-Hang Concurrent Snapshot",
            when {
                cMs < 0 -> CheckStatus.FAIL
                cMs > 4_000L -> CheckStatus.WARN
                else -> CheckStatus.PASS
            },
            cMs.coerceAtLeast(0L),
            if (cMs >= 0) "Snapshot returned in ${cMs}ms during GMS install" else "Deadlocked/timed out"
        )

        if (isTempTarget && !cancelled.get()) {
            val t2 = SystemClock.elapsedRealtime()
            val uninstallOk = runWithTimeout(20_000L) { core.uninstallGms(targetUserId) } == true
            val afterDisable = runCatching { core.isInstallGms(targetUserId) }.getOrDefault(true)
            val reInstall = runWithTimeout(30_000L) { core.installGms(targetUserId) }
            val afterReEnable = runCatching { core.isInstallGms(targetUserId) }.getOrDefault(false)
            val cycleOk = uninstallOk && !afterDisable && reInstall?.success == true && afterReEnable
            addCheck(
                stage,
                "GMS Disable -> Re-Enable Cycle",
                if (cycleOk) CheckStatus.PASS else CheckStatus.FAIL,
                SystemClock.elapsedRealtime() - t2,
                "disableOk=$uninstallOk, afterDisable=$afterDisable, reEnableOk=${reInstall?.success}, afterReEnable=$afterReEnable"
            )
        }
    }

    // =========================================================================
    // FAST ADAPTIVE SINGLE-APP LAUNCH, SCREENSHOT, LOGCAT & FORCE-STOP
    // =========================================================================
    private fun testSingleAppLaunch(
        core: BlackBoxCore,
        sessionDir: File,
        index: Int,
        userId: Int,
        packageName: String,
        label: String,
        isTempClone: Boolean,
        cloneDurationMs: Long?
    ): AppLaunchReport {
        val pm = appContext.packageManager
        val pkgInfo = runCatching { pm.getPackageInfo(packageName, 0) }.getOrNull()
        val versionName = pkgInfo?.versionName ?: "?"
        val splitCount = pkgInfo?.applicationInfo?.splitSourceDirs?.size ?: 0

        val hasGms = runCatching { core.isInstalled(GmsCore.GMS_PKG, userId) }.getOrDefault(false)
        val hasGsf = runCatching { core.isInstalled(GmsCore.GSF_PKG, userId) }.getOrDefault(false)
        val hasVending = runCatching { core.isInstalled(GmsCore.VENDING_PKG, userId) }.getOrDefault(false)
        val gmsInstalled = runCatching { core.isInstallGms(userId) }.getOrDefault(false)
        val gmsFlags = "gms=${if (hasGms) "Y" else "N"},gsf=${if (hasGsf) "Y" else "N"},vending=${if (hasVending) "Y" else "N"}"

        runCatching { core.stopPackage(packageName, userId) }
        Thread.sleep(200L)

        val baselinePids = getVirtualChildPids().keys
        val baselineCrashCount = runCatching { GuestCrashJournal.list(appContext).size }.getOrDefault(0)
        val startWall = System.currentTimeMillis()
        val logcatSince = logcatTimeFmt.format(Date(startWall))
        val launchMono = SystemClock.elapsedRealtime()

        val launchOk = runWithTimeout(10_000L) { core.launchApk(packageName, userId) } == true

        val seenPids = LinkedHashSet<Int>()
        var peakPssMb = 0.0
        var earlyCrashDetected = false
        var gmsUnsupportedDetected = false
        var screenAnalysis = ScreenAnalysis(captured = false, verdict = if (config.captureScreenshots) "PENDING" else "DISABLED")

        if (launchOk) {
            var lastLogPoll = 0L
            var firstShotTried = false
            val shotFile = File(sessionDir, "shot_${index}_${packageName}.jpg")

            while (!cancelled.get()) {
                val elapsed = SystemClock.elapsedRealtime() - launchMono
                val childProcs = getVirtualChildPids()
                val targetPids = childProcs.keys.filter { it !in baselinePids }.ifEmpty { childProcs.keys.toList() }
                if (targetPids.isNotEmpty()) {
                    seenPids.addAll(targetPids)
                    val pss = readMaxPssMb(targetPids)
                    if (pss > peakPssMb) peakPssMb = pss
                }

                // Fast logcat crash poll every 1.1s
                if (elapsed - lastLogPoll >= 1_100L) {
                    lastLogPoll = elapsed
                    val snippet = readLogcatSince(logcatSince, 300)
                    if (containsFatalCrash(snippet)) {
                        earlyCrashDetected = true
                        break
                    }
                    if (snippet.contains("won't run without Google Play services", ignoreCase = true) ||
                        snippet.contains("GooglePlayServicesUtil: Google Play services out of date", ignoreCase = true)
                    ) {
                        gmsUnsupportedDetected = true
                    }
                }

                // Adaptive early-exit: once minDwellMs passes and process is alive, snap screenshot;
                // if UI actually rendered (non-blank), move on immediately instead of wasting seconds!
                if (!firstShotTried && elapsed >= config.minDwellMs) {
                    firstShotTried = true
                    if (config.captureScreenshots && screenCapturer?.isReady() == true) {
                        screenAnalysis = screenCapturer.captureJpeg(shotFile)
                        if (screenAnalysis.captured && screenAnalysis.verdict == "UI_RENDERED" && seenPids.isNotEmpty()) {
                            break
                        }
                    } else if (seenPids.isNotEmpty()) {
                        // Without screen capture, 2.5s alive with no crash is plenty
                        if (elapsed >= config.minDwellMs + 300L) break
                    }
                }

                if (elapsed >= config.maxDwellMs) {
                    if (config.captureScreenshots && screenCapturer?.isReady() == true) {
                        screenAnalysis = screenCapturer.captureJpeg(shotFile)
                    }
                    break
                }
                Thread.sleep(350L)
            }

            if (earlyCrashDetected && !screenAnalysis.captured && config.captureScreenshots && screenCapturer?.isReady() == true) {
                screenAnalysis = screenCapturer.captureJpeg(shotFile)
            }
        }

        val dwellObservedMs = SystemClock.elapsedRealtime() - launchMono
        val preStopPids = getVirtualChildPids().keys
        val survivedDwell = launchOk && !earlyCrashDetected && (seenPids.any { it in preStopPids } || preStopPids.isNotEmpty())

        val windowLogcat = readLogcatSince(logcatSince, 700)
        if (windowLogcat.isNotBlank()) {
            allLogcat.appendLine("===== LAUNCH: $packageName (u$userId) =====")
            allLogcat.appendLine(windowLogcat.takeLast(12_000))
        }
        val newCrashes = runCatching { GuestCrashJournal.list(appContext).drop(baselineCrashCount) }.getOrDefault(emptyList())

        // Bring AutoTestActivity home WHILE our UID owns the visible :pN window, then stop clone
        runCatching { bringHomeCallback() }
        Thread.sleep(250L)
        runCatching { core.stopPackage(packageName, userId) }
        Thread.sleep(550L)

        val postStopPids = getVirtualChildPids().keys
        val stopVerified = seenPids.isEmpty() || seenPids.none { it in postStopPids }

        val findings = LogAnalyzer.analyze(windowLogcat)
        val hasFatal = earlyCrashDetected || newCrashes.isNotEmpty() ||
            findings.any { it.category == LogAnalyzer.Category.FATAL_CRASH || it.category == LogAnalyzer.Category.NATIVE_CRASH || it.category == LogAnalyzer.Category.ANR }
        val hasGmsDialog = gmsUnsupportedDetected ||
            windowLogcat.contains("won't run without Google Play services", ignoreCase = true)
        val hasNonFatalErr = findings.any {
            it.category == LogAnalyzer.Category.SECURITY_DENIED ||
                it.category == LogAnalyzer.Category.PROVIDER_DENIED ||
                it.category == LogAnalyzer.Category.BIND_FAILURE ||
                it.category == LogAnalyzer.Category.OTHER_ERROR
        }
        val blankScreen = screenAnalysis.captured &&
            (screenAnalysis.verdict == "BLANK_BLACK_SCREEN" ||
                screenAnalysis.verdict == "BLANK_WHITE_SCREEN" ||
                screenAnalysis.verdict == "UNIFORM_STUCK_SCREEN")

        val highlights = mutableListOf<String>()
        if (!launchOk) highlights.add("launchApk() returned false")
        if (hasGmsDialog) highlights.add("Google Play Services unsupported dialog")
        newCrashes.forEach { c -> highlights.add("Crash: ${c.exceptionClass}: ${c.message.take(110)}") }
        findings.take(5).forEach { f -> highlights.add("[${f.category.displayLabel}] x${f.count} ${f.signature}") }
        if (blankScreen) highlights.add("${screenAnalysis.verdict} (luma=${screenAnalysis.avgLuma})")
        if (!stopVerified) highlights.add("Process PID stayed alive after stopPackage")

        val status = when {
            !launchOk || hasFatal || hasGmsDialog -> CheckStatus.FAIL
            !survivedDwell || blankScreen || !stopVerified || hasNonFatalErr -> CheckStatus.WARN
            else -> CheckStatus.PASS
        }
        val summary = when (status) {
            CheckStatus.PASS -> "OK (${String.format(Locale.US, "%.0fMB", peakPssMb)}, ${screenAnalysis.verdict})"
            CheckStatus.WARN -> highlights.firstOrNull() ?: "Warn (${screenAnalysis.verdict})"
            CheckStatus.FAIL -> highlights.firstOrNull() ?: "Launch/Crash failure"
            CheckStatus.SKIP -> "Skipped"
        }

        return AppLaunchReport(
            packageName = packageName,
            label = label,
            userId = userId,
            isTempClone = isTempClone,
            versionName = versionName,
            splitCount = splitCount,
            cloneDurationMs = cloneDurationMs,
            gmsInstalled = gmsInstalled,
            gmsCoreFlags = gmsFlags,
            launchReturned = launchOk,
            survivedDwell = survivedDwell,
            dwellObservedMs = dwellObservedMs,
            detectedPids = seenPids.toList(),
            peakPssMb = peakPssMb,
            stopVerified = stopVerified,
            screen = screenAnalysis,
            status = status,
            summary = summary,
            errorHighlights = highlights,
            rawErrorLines = extractErrorLines(windowLogcat)
        )
    }

    // =========================================================================
    // STAGE 4: ALL SWIFTSPACE SUBSYSTEMS ROUND-TRIP AUDIT
    // =========================================================================
    private fun runAllSubsystemChecks() {
        val stage = "Stage 4: Subsystems"

        // 1. Fake GPS IPC Round-Trip
        val t0 = SystemClock.elapsedRealtime()
        val gpsOk = runCatching {
            val uid = 9998
            val pkg = "com.swiftspace.autotest.gps"
            val locMgr = BLocationManager.get()
            val prevPattern = locMgr.getPattern(uid, pkg)
            val prevLoc = locMgr.getLocation(uid, pkg)
            locMgr.setLocation(uid, pkg, BLocation(37.7749, -122.4194))
            locMgr.setPattern(uid, pkg, BLocationManager.OWN_MODE)
            val rp = locMgr.getPattern(uid, pkg)
            val rl = locMgr.getLocation(uid, pkg)
            if (prevLoc != null) locMgr.setLocation(uid, pkg, prevLoc)
            locMgr.setPattern(uid, pkg, prevPattern)
            rp == BLocationManager.OWN_MODE && rl != null && kotlin.math.abs(rl.latitude - 37.7749) < 0.001
        }.getOrDefault(false)
        addCheck(stage, "Fake GPS IPC Round-Trip", if (gpsOk) CheckStatus.PASS else CheckStatus.FAIL, SystemClock.elapsedRealtime() - t0, if (gpsOk) "BLocationManager read/write verified" else "GPS IPC mismatch")

        // 2. Location Favorites Store Round-Trip
        val t1 = SystemClock.elapsedRealtime()
        val favOk = runCatching {
            val entry = LocationFavoritesStore.add(appContext, "__autotest_spot__", 24.8607, 67.0011)
            val found = LocationFavoritesStore.getAll(appContext).any { it.id == entry.id }
            LocationFavoritesStore.remove(appContext, entry.id)
            val gone = LocationFavoritesStore.getAll(appContext).none { it.id == entry.id }
            found && gone
        }.getOrDefault(false)
        addCheck(stage, "Location Favorites Store", if (favOk) CheckStatus.PASS else CheckStatus.FAIL, SystemClock.elapsedRealtime() - t1, if (favOk) "Add/Read/Remove verified" else "Favorites persistence failed")

        // 3. Clone Customization Badge Round-Trip
        val t2 = SystemClock.elapsedRealtime()
        val badgeOk = runCatching {
            val uid = 9998
            val pkg = "com.swiftspace.autotest.badge"
            CloneCustomization.setBadge(appContext, uid, pkg, "QA", Color.GREEN)
            val read = CloneCustomization.getBadgeText(appContext, uid, pkg)
            CloneCustomization.clear(appContext, uid, pkg)
            val cleared = CloneCustomization.getBadgeText(appContext, uid, pkg)
            read == "QA" && cleared.isEmpty()
        }.getOrDefault(false)
        addCheck(stage, "Clone Badge Customization", if (badgeOk) CheckStatus.PASS else CheckStatus.FAIL, SystemClock.elapsedRealtime() - t2, if (badgeOk) "Set/Read/Clear verified" else "Badge store failed")

        // 4. App Lock Per-Clone Toggle Integrity (without modifying user's PIN!)
        val t3 = SystemClock.elapsedRealtime()
        val lockOk = runCatching {
            val key = "c:9998:com.swiftspace.autotest.lock"
            AppLockManager.setCloneLocked(appContext, key, true)
            val locked = AppLockManager.isCloneLocked(appContext, key)
            AppLockManager.setCloneLocked(appContext, key, false)
            val unlocked = !AppLockManager.isCloneLocked(appContext, key)
            locked && unlocked
        }.getOrDefault(false)
        addCheck(stage, "App Lock Clone Policy", if (lockOk) CheckStatus.PASS else CheckStatus.FAIL, SystemClock.elapsedRealtime() - t3, "hasPin=${AppLockManager.hasPin(appContext)}, toggleOk=$lockOk")

        // 5. Isolation & Clipboard Policy Store
        val t4 = SystemClock.elapsedRealtime()
        val isoOk = runCatching {
            val prevStrict = IsolationPolicyStore.isStrictIsolation(appContext)
            val prevClip = IsolationPolicyStore.isClipboardGuardEnabled(appContext)
            IsolationPolicyStore.syncToBridge(appContext)
            "strict=$prevStrict, clipGuard=$prevClip"
        }.getOrNull()
        addCheck(stage, "Isolation & Privacy Bridge", if (isoOk != null) CheckStatus.PASS else CheckStatus.FAIL, SystemClock.elapsedRealtime() - t4, isoOk ?: "syncToBridge failed")

        // 6. Backup JSON Round-Trip
        val t5 = SystemClock.elapsedRealtime()
        val backupOk = runCatching {
            val json = JSONObject().apply {
                put("formatVersion", 1)
                put("app", "SwiftSpace")
                put("locationFavorites", LocationFavoritesStore.toJsonArray(appContext))
                put("locationMotion", LocationMotionPrefs.exportJson(appContext))
                put("cloneBadges", CloneCustomization.exportBadgesJson(appContext))
            }.toString()
            val parsed = JSONObject(json)
            parsed.getString("app") == "SwiftSpace" && parsed.getInt("formatVersion") == 1
        }.getOrDefault(false)
        addCheck(stage, "Backup JSON Serialization", if (backupOk) CheckStatus.PASS else CheckStatus.FAIL, SystemClock.elapsedRealtime() - t5, if (backupOk) "Export/Parse verified" else "JSON failed")

        // 7. CloneStore Reconcile & Duplicate Guard
        val t6 = SystemClock.elapsedRealtime()
        val storeCheck = runCatching {
            val core = BlackBoxCore.get()
            val map = LinkedHashMap<Int, List<String>>()
            for (u in core.users) {
                map[u.id] = core.getInstalledApplications(0, u.id)?.map { it.packageName }.orEmpty()
            }
            CloneStore.reconcile(map)
            val after = CloneStore.groupClones(CloneStore.currentGroup().id)
            val dups = after.size - after.map { it.key }.toSet().size
            after.size to dups
        }.getOrNull()
        addCheck(
            stage,
            "CloneStore Reconcile & Dedup",
            if (storeCheck != null && storeCheck.second == 0) CheckStatus.PASS else CheckStatus.FAIL,
            SystemClock.elapsedRealtime() - t6,
            if (storeCheck != null) "clones=${storeCheck.first}, duplicates=${storeCheck.second}" else "Reconcile error"
        )

        // 8. Virtual Process Hygiene (0 orphan :pN processes left running)
        val t7 = SystemClock.elapsedRealtime()
        val remainingProcs = getVirtualChildPids()
        addCheck(
            stage,
            "Process Hygiene (Zero Zombies)",
            if (remainingProcs.isEmpty()) CheckStatus.PASS else CheckStatus.WARN,
            SystemClock.elapsedRealtime() - t7,
            if (remainingProcs.isEmpty()) "0 virtual :pN child processes lingering" else "Lingering: ${remainingProcs.values}"
        )
    }

    // =========================================================================
    // APP DISCOVERY & WAVE CLEANUP
    // =========================================================================
    private fun snapshotRealUserClones(): List<CloneStore.Clone> {
        val core = runCatching { BlackBoxCore.get() }.getOrNull() ?: return emptyList()
        val liveIds = runCatching { core.users.map { it.id }.toSet() }.getOrDefault(emptySet())
        val group = CloneStore.currentGroup()
        return CloneStore.groupClones(group.id).filter { c ->
            c.userId in liveIds &&
                !CloneStore.isHelper(c.packageName) &&
                runCatching { core.isInstalled(c.packageName, c.userId) }.getOrDefault(false)
        }
    }

    private fun pickCandidateHostApps(existingPkgs: Set<String>, limit: Int): List<ApplicationInfo> {
        val pm = appContext.packageManager
        val selfPkg = appContext.packageName
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launchablePkgs = runCatching {
            pm.queryIntentActivities(launcherIntent, 0).mapNotNull { it.activityInfo?.packageName }.toSet()
        }.getOrDefault(emptySet())

        val allApps = runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList())
            .filter { ai ->
                ai.packageName != selfPkg &&
                    ai.packageName in launchablePkgs &&
                    !GmsCore.isGoogleAppOrService(ai.packageName) &&
                    !CloneStore.isHelper(ai.packageName) &&
                    (ai.flags and ApplicationInfo.FLAG_SYSTEM) == 0
            }

        val byPkg = allApps.associateBy { it.packageName }
        val picked = LinkedHashMap<String, ApplicationInfo>()

        // 1. High-priority social/GMS apps first
        for (pkg in priorityPackages) {
            if (picked.size >= limit) break
            val ai = byPkg[pkg] ?: continue
            if (pkg !in existingPkgs) picked[pkg] = ai
        }
        // 2. Remaining non-existing user apps (split APKs + lightweight first for crisp coverage)
        val remaining = allApps
            .filter { it.packageName !in picked && it.packageName !in existingPkgs }
            .sortedWith(
                compareByDescending<ApplicationInfo> { !it.splitSourceDirs.isNullOrEmpty() }
                    .thenBy { runCatching { File(it.sourceDir).length() }.getOrDefault(Long.MAX_VALUE) }
            )
        for (ai in remaining) {
            if (picked.size >= limit) break
            picked[ai.packageName] = ai
        }
        return picked.values.toList()
    }

    private fun cleanupActiveWaveClones(recordCheck: Boolean) {
        if (activeTempClones.isEmpty()) return
        val core = runCatching { BlackBoxCore.get() }.getOrNull() ?: return
        val t0 = SystemClock.elapsedRealtime()
        var removed = 0
        val snapshot = activeTempClones.toList()
        activeTempClones.clear()
        for (tc in snapshot) {
            runCatching { core.stopPackage(tc.packageName, tc.userId) }
            runCatching { core.uninstallPackageAsUser(tc.packageName, tc.userId) }
            runCatching { core.deleteUser(tc.userId) }
            runCatching { CloneStore.removeClone(CloneStore.cloneKey(tc.userId, tc.packageName)) }
            removed++
        }
        if (recordCheck) {
            addCheck("Cleanup", "Remove Temp Test Clones", CheckStatus.PASS, SystemClock.elapsedRealtime() - t0, "Cleaned $removed temp clone(s)")
        }
    }

    // =========================================================================
    // TELEMETRY & LOGGING HELPERS
    // =========================================================================
    private fun recordAppReport(report: AppLaunchReport) {
        appReports.add(report)
        appsDone++
        addCheck("Live Launch", "${report.label} (u${report.userId})", report.status, report.dwellObservedMs, report.summary)
    }

    private fun appPercent(): Int {
        if (totalAppsPlanned <= 0) return currentPercent
        return (10 + (appsDone * 78 / totalAppsPlanned)).coerceIn(10, 88)
    }

    private fun updateAppProgress(label: String) {
        val p = appReports.count { it.status == CheckStatus.PASS }
        val f = appReports.count { it.status == CheckStatus.FAIL }
        val w = appReports.count { it.status == CheckStatus.WARN }
        updateStep("App ${appsDone + 1}/$totalAppsPlanned: $label (P:$p W:$w F:$f)", appPercent())
    }

    private fun getVirtualChildPids(): Map<Int, String> {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return emptyMap()
        val prefix = "${appContext.packageName}:p"
        val map = LinkedHashMap<Int, String>()
        runCatching {
            am.runningAppProcesses?.forEach { proc ->
                if (proc.processName != null && proc.processName.startsWith(prefix)) {
                    map[proc.pid] = proc.processName
                }
            }
        }
        return map
    }

    private fun readMaxPssMb(pids: List<Int>): Double {
        if (pids.isEmpty()) return 0.0
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 0.0
        return runCatching {
            val infos = am.getProcessMemoryInfo(pids.toIntArray())
            (infos.maxOfOrNull { it.totalPss } ?: 0) / 1024.0
        }.getOrDefault(0.0)
    }

    private fun readLogcatSince(sinceTimestamp: String, maxLines: Int): String {
        return runCatching {
            val proc = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-v", "threadtime", "-t", sinceTimestamp))
            val text = proc.inputStream.bufferedReader().use { it.readText() }
            runCatching { proc.waitFor(2, TimeUnit.SECONDS) }
            val lines = text.lines()
            if (lines.size > maxLines) lines.takeLast(maxLines).joinToString("\n") else text
        }.getOrDefault("")
    }

    private fun containsFatalCrash(logText: String): Boolean {
        return logText.contains("FATAL EXCEPTION") ||
            logText.contains("Fatal signal 11") ||
            logText.contains("Fatal signal 6") ||
            logText.contains("SIGSEGV") ||
            logText.contains("SIGABRT")
    }

    private fun extractErrorLines(logText: String): List<String> {
        if (logText.isBlank()) return emptyList()
        val out = LinkedHashSet<String>()
        val lines = logText.lines()
        for (i in lines.indices) {
            val l = lines[i].trim()
            if (l.isEmpty()) continue
            val interesting = l.contains("FATAL EXCEPTION") ||
                l.contains("Fatal signal") ||
                l.contains("AndroidRuntime: ") ||
                l.contains("Exception:") ||
                l.contains("Error:") ||
                l.contains("DeadObjectException") ||
                l.contains("SecurityException") ||
                l.contains("NoSuchMethod") ||
                l.contains("Play services", ignoreCase = true) ||
                l.contains("GmsCore", ignoreCase = true)
            if (interesting) {
                out.add(l.take(220))
                if (l.contains("FATAL EXCEPTION") && i + 1 < lines.size) {
                    for (j in (i + 1)..minOf(i + 5, lines.lastIndex)) {
                        out.add(lines[j].trim().take(220))
                    }
                }
            }
            if (out.size >= 14) break
        }
        return out.toList()
    }

    private fun <T> runWithTimeout(timeoutMs: Long, block: () -> T): T? {
        val future = watchdogPool.submit(Callable { block() })
        return try {
            future.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: Exception) {
            future.cancel(true)
            null
        }
    }

    private fun addCheck(stage: String, name: String, status: CheckStatus, durationMs: Long, detail: String) {
        checks.add(CheckResult(stage, name, status, durationMs, detail))
        log("[${status.badge}] $name (${durationMs}ms): $detail")
    }

    private fun updateStage(stage: String, step: String, percent: Int) {
        currentStage = stage
        currentStep = step
        currentPercent = percent
        log(">> $stage — $step")
    }

    private fun updateStep(step: String, percent: Int) {
        currentStep = step
        currentPercent = percent
        log("   $step")
    }

    private fun log(msg: String) {
        val stamp = timeFmt.format(Date())
        liveLog.add("[$stamp] $msg")
        if (liveLog.size > 400) liveLog.removeAt(0)
        emitProgress()
    }

    private fun emitProgress() {
        onProgress(
            AutoTestProgress(
                running = true,
                cancelled = cancelled.get(),
                completed = false,
                stageTitle = currentStage,
                stepDetail = currentStep,
                percent = currentPercent,
                appsCompleted = appsDone,
                appsTotal = totalAppsPlanned,
                startedAtMs = startedAtMs,
                liveLog = liveLog.toList(),
                checks = checks.toList(),
                appReports = appReports.toList(),
                screenshotCount = appReports.count { it.screen.captured }
            )
        )
    }
}
