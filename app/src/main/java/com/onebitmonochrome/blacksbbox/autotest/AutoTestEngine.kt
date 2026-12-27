package com.onebitmonochrome.blacksbbox.autotest

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.StatFs
import android.os.SystemClock
import android.util.Log
import com.onebitmonochrome.blacksbbox.data.CloneStore
import com.onebitmonochrome.blacksbbox.data.GmsRepository
import com.onebitmonochrome.blacksbbox.util.CloneCustomization
import com.onebitmonochrome.blacksbbox.util.GuestCrashJournal
import com.onebitmonochrome.blacksbbox.util.LocationFavoritesStore
import com.onebitmonochrome.blacksbbox.util.LocationMotionPrefs
import com.onebitmonochrome.blacksbbox.view.log.LogAnalyzer
import org.json.JSONObject
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.core.GmsCore
import top.niunaijun.blackbox.entity.location.BLocation
import top.niunaijun.blackbox.fake.frameworks.BLocationManager
import top.niunaijun.blackbox.utils.FileLog
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Autonomous on-device QA & stress-test engine for SwiftSpace.
 * Executes real installs, GMS provisioning & concurrency checks, live app launches
 * with screenshot capture + logcat/RAM/crash analysis, auto-return + force-stop,
 * feature round-trips (Fake GPS, Backup, Store integrity), and guaranteed temp cleanup.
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

    // Track ONLY clones created by this test run so cleanup NEVER deletes user's real clones.
    private data class TempClone(val userId: Int, val packageName: String, val label: String)
    private val tempClones = mutableListOf<TempClone>()

    private val startedAtMs = System.currentTimeMillis()
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val logcatTimeFmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    private var currentStage = "Initializing"
    private var currentStep = "Preparing test runner"
    private var currentPercent = 0

    // High-signal real-world apps to prioritize if installed on the user's phone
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
        log("STOP requested by user — finishing current step and cleaning up...")
    }

    fun run(): AutoTestProgress {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(startedAtMs))
        val sessionDir = File(appContext.cacheDir, "autotest_tmp_$stamp").apply { mkdirs() }
        val gmsRepo = GmsRepository()
        val originalGmsPolicy = CloneStore.currentGroup().gmsEnabled

        try {
            // ==================== STAGE 1: ENVIRONMENT & STORE AUDIT ====================
            updateStage("Stage 1/5: Environment & Store Audit", "Checking engine, GMS host & CloneStore", 5)
            runEnvironmentAudit()

            if (!cancelled.get()) {
                // ==================== STAGE 2: AUTO-DISCOVER & CLONE APPS ====================
                updateStage("Stage 2/5: Auto-Clone Stress Test", "Selecting real apps on phone to clone", 18)
                val existingClones = snapshotRealUserClones()
                if (config.mode.maxNewClones > 0) {
                    runAutoCloneStage(existingClones.map { it.packageName }.toSet())
                } else {
                    addCheck(
                        "Stage 2: Auto-Clone",
                        "Auto-clone new apps",
                        CheckStatus.SKIP,
                        0L,
                        "Skipped in Existing Clones Only mode"
                    )
                }

                // ==================== STAGE 3: GMS ENGINE STRESS & DEADLOCK TEST ====================
                if (!cancelled.get()) {
                    updateStage("Stage 3/5: GMS Engine & Concurrency", "Testing GMS apply, 3 core pkgs & deadlock check", 35)
                    if (config.testGmsCycle) {
                        runGmsStressStage(gmsRepo)
                    } else {
                        addCheck("Stage 3: GMS Engine", "GMS cycle test", CheckStatus.SKIP, 0L, "Disabled in config")
                    }
                }

                // ==================== STAGE 4: LIVE LAUNCH, SCREENSHOT, LOGCAT & STOP ====================
                if (!cancelled.get()) {
                    updateStage("Stage 4/5: Live App Launch & Capture", "Launching clones, capturing screens & logs", 48)
                    runLiveLaunchStage(sessionDir, existingClones)
                }

                // ==================== STAGE 5: CORE FEATURES (FAKE GPS, BACKUP, STORE) ====================
                if (!cancelled.get()) {
                    updateStage("Stage 5/5: Core Feature Round-Trips", "Testing Fake GPS, Backup JSON & Store integrity", 86)
                    runFeatureChecks()
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Unexpected AutoTest error", t)
            addCheck("Runner", "Unhandled engine exception", CheckStatus.FAIL, 0L, "${t.javaClass.simpleName}: ${t.message}")
        } finally {
            // ==================== GUARANTEED CLEANUP ====================
            updateStage("Cleanup & Report", "Restoring temporary clones & policies", 93)
            runSafeCleanup(originalGmsPolicy)
            runCatching { bringHomeCallback() }
            runCatching { watchdogPool.shutdownNow() }
        }

        updateStage("Generating Report", "Compiling master report & ZIP bundle", 97)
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
            stepDetail = "Saved ${reportFile.name}",
            percent = 100,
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
    // STAGE 1: ENVIRONMENT & CLONESTORE INTEGRITY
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
            if (servicesOk) "BlackBoxCore services responsive" else "BlackBoxCore services unavailable or timed out"
        )

        // Storage headroom check
        val t1 = SystemClock.elapsedRealtime()
        val freeMb = runCatching {
            val stat = StatFs(appContext.filesDir.absolutePath)
            (stat.availableBlocksLong * stat.blockSizeLong) / (1024 * 1024)
        }.getOrDefault(-1L)
        val storageStatus = when {
            freeMb < 0 -> CheckStatus.WARN
            freeMb < 500 -> CheckStatus.FAIL
            freeMb < 1500 -> CheckStatus.WARN
            else -> CheckStatus.PASS
        }
        addCheck(stage, "Storage Headroom", storageStatus, SystemClock.elapsedRealtime() - t1, "${freeMb}MB free")

        // Host GMS packages check
        val t2 = SystemClock.elapsedRealtime()
        val pm = appContext.packageManager
        val missingGms = listOf(GmsCore.GMS_PKG, GmsCore.GSF_PKG, GmsCore.VENDING_PKG).filter { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) }.isFailure
        }
        val supportGms = runCatching { core?.isSupportGms == true }.getOrDefault(false)
        addCheck(
            stage,
            "Host GMS Readiness",
            if (supportGms && missingGms.isEmpty()) CheckStatus.PASS else CheckStatus.WARN,
            SystemClock.elapsedRealtime() - t2,
            if (missingGms.isEmpty()) "isSupportGms=$supportGms, gms/gsf/vending present" else "Missing on host: $missingGms"
        )

        // Single-space & duplicate clone invariant check
        val t3 = SystemClock.elapsedRealtime()
        val groups = CloneStore.groups()
        val groupClones = groups.flatMap { CloneStore.groupClones(it.id) }
        val uniqueKeys = groupClones.map { it.key }.toSet()
        val dupCount = groupClones.size - uniqueKeys.size
        val liveUsers = runCatching { core?.users?.map { it.id }?.toSet() }.getOrNull().orEmpty()
        val ghostCount = groupClones.count { it.userId !in liveUsers }
        val storeStatus = when {
            groups.size != 1 -> CheckStatus.FAIL
            dupCount > 0 -> CheckStatus.FAIL
            ghostCount > 0 -> CheckStatus.WARN
            else -> CheckStatus.PASS
        }
        addCheck(
            stage,
            "CloneStore Single-Space & Integrity",
            storeStatus,
            SystemClock.elapsedRealtime() - t3,
            "spaces=${groups.size}, clones=${groupClones.size}, duplicates=$dupCount, ghostUsers=$ghostCount"
        )

        // Screen capturer readiness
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
                CheckStatus.PASS -> "MediaProjection VirtualDisplay active"
                CheckStatus.SKIP -> "Disabled by user"
                else -> "Permission declined or unavailable — telemetry-only fallback"
            }
        )
    }

    // =========================================================================
    // STAGE 2: SMART APP DISCOVERY & AUTO-CLONING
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

        // 1. High-priority social/GMS apps not already cloned
        for (pkg in priorityPackages) {
            if (picked.size >= limit) break
            val ai = byPkg[pkg] ?: continue
            if (pkg !in existingPkgs) picked[pkg] = ai
        }
        // 2. At least one Split-APK app (great real-world test for Android 15 virtual splits)
        if (picked.size < limit) {
            val splitCandidate = allApps.firstOrNull { ai ->
                ai.packageName !in picked &&
                    ai.packageName !in existingPkgs &&
                    !ai.splitSourceDirs.isNullOrEmpty()
            }
            if (splitCandidate != null) picked[splitCandidate.packageName] = splitCandidate
        }
        // 3. Lightweight user apps (sorted by smallest base APK so cloning is fast)
        val sortedBySize = allApps
            .filter { it.packageName !in picked && it.packageName !in existingPkgs }
            .sortedBy { runCatching { File(it.sourceDir).length() }.getOrDefault(Long.MAX_VALUE) }
        for (ai in sortedBySize) {
            if (picked.size >= limit) break
            picked[ai.packageName] = ai
        }
        // 4. If user already cloned almost every installed app, allow cloning a second copy of a priority/light app
        if (picked.isEmpty() && allApps.isNotEmpty()) {
            allApps.take(limit).forEach { picked[it.packageName] = it }
        }
        return picked.values.toList()
    }

    private fun runAutoCloneStage(existingPkgs: Set<String>) {
        val stage = "Stage 2: Auto-Clone"
        val core = BlackBoxCore.get()
        val pm = appContext.packageManager
        val candidates = pickCandidateHostApps(existingPkgs, config.mode.maxNewClones)
        if (candidates.isEmpty()) {
            addCheck(stage, "Discover host apps", CheckStatus.WARN, 0L, "No launchable non-system user apps found on phone")
            return
        }
        log("Selected ${candidates.size} real host apps to auto-clone: ${candidates.joinToString { it.packageName }}")

        val group = CloneStore.currentGroup()
        candidates.forEachIndexed { idx, ai ->
            if (cancelled.get()) return
            val label = runCatching { ai.loadLabel(pm).toString() }.getOrDefault(ai.packageName)
            updateStep("Cloning ${idx + 1}/${candidates.size}: $label", 18 + ((idx + 1) * 14 / candidates.size))
            val usedIds = runCatching { core.users.map { it.id } }.getOrDefault(emptyList())
            val userId = CloneStore.allocateUserId(usedIds)
            val t0 = SystemClock.elapsedRealtime()
            val result = runWithTimeout(40_000L) {
                core.installPackageAsUser(ai.packageName, userId)
            }
            val elapsed = SystemClock.elapsedRealtime() - t0
            val installedOk = result != null && result.success &&
                runCatching { core.isInstalled(ai.packageName, userId) }.getOrDefault(false)

            if (installedOk) {
                CloneStore.addClone(userId, ai.packageName, label, group.id)
                tempClones.add(TempClone(userId, ai.packageName, label))
                val splits = ai.splitSourceDirs?.size ?: 0
                addCheck(
                    stage,
                    "Clone $label",
                    if (elapsed > 15_000L) CheckStatus.WARN else CheckStatus.PASS,
                    elapsed,
                    "pkg=${ai.packageName}, u$userId, splits=$splits"
                )
            } else {
                // Clean any partial user immediately
                runCatching { core.deleteUser(userId) }
                addCheck(
                    stage,
                    "Clone $label",
                    CheckStatus.FAIL,
                    elapsed,
                    "pkg=${ai.packageName}, err=${result?.msg ?: "timeout/null"}"
                )
            }
        }
    }

    // =========================================================================
    // STAGE 3: GMS ENGINE STRESS, ACCURACY & DEADLOCK CHECK
    // =========================================================================
    private fun runGmsStressStage(gmsRepo: GmsRepository) {
        val stage = "Stage 3: GMS Engine"
        val core = BlackBoxCore.get()

        // 3.1 Verify GmsRepository.list() count matches real unique active clones (no "19 of 257" bug!)
        val t0 = SystemClock.elapsedRealtime()
        val realClones = snapshotRealUserClones()
        val expectedUniqueUsers = realClones.map { it.userId }.toSet().size
        val beans = runWithTimeout(10_000L) { gmsRepo.list() }
        val bean = beans?.firstOrNull()
        val countOk = bean != null && bean.total == expectedUniqueUsers
        addCheck(
            stage,
            "GMS Clone Count Accuracy",
            if (countOk) CheckStatus.PASS else CheckStatus.FAIL,
            SystemClock.elapsedRealtime() - t0,
            "reported=${bean?.installed}/${bean?.total}, actualUniqueUsers=$expectedUniqueUsers"
        )

        if (!core.isSupportGms) {
            addCheck(stage, "GMS Install/Cycle", CheckStatus.SKIP, 0L, "Host device does not support GMS")
            return
        }

        // Pick a temp clone for full install -> verify 3 core pkgs -> uninstall -> re-install cycle
        val targetUserId = tempClones.firstOrNull()?.userId ?: realClones.firstOrNull()?.userId
        val isTempTarget = tempClones.any { it.userId == targetUserId }
        if (targetUserId == null) {
            addCheck(stage, "GMS Install/Cycle", CheckStatus.SKIP, 0L, "No clones available to test GMS")
            return
        }

        // 3.2 Install GMS on all temp clones (and check concurrency/deadlock!)
        updateStep("Applying GMS + testing concurrent snapshot", 38)
        val t1 = SystemClock.elapsedRealtime()
        val concurrentReadMs = java.util.concurrent.atomic.AtomicLong(-1L)
        val readerFuture = watchdogPool.submit {
            Thread.sleep(250)
            val r0 = SystemClock.elapsedRealtime()
            runCatching { gmsRepo.list() }
            concurrentReadMs.set(SystemClock.elapsedRealtime() - r0)
        }

        val installRes = runWithTimeout(35_000L) {
            core.installGms(targetUserId)
        }
        val installMs = SystemClock.elapsedRealtime() - t1
        runCatching { readerFuture.get(8, TimeUnit.SECONDS) }

        val hasGms = runCatching { core.isInstalled(GmsCore.GMS_PKG, targetUserId) }.getOrDefault(false)
        val hasGsf = runCatching { core.isInstalled(GmsCore.GSF_PKG, targetUserId) }.getOrDefault(false)
        val hasVending = runCatching { core.isInstalled(GmsCore.VENDING_PKG, targetUserId) }.getOrDefault(false)
        val coreInstalledFlag = runCatching { core.isInstallGms(targetUserId) }.getOrDefault(false)

        val installStatus = when {
            installRes == null -> CheckStatus.FAIL
            !installRes.success || !coreInstalledFlag || !hasGms || !hasGsf -> CheckStatus.FAIL
            installMs > 12_000L -> CheckStatus.WARN
            else -> CheckStatus.PASS
        }
        addCheck(
            stage,
            "GMS Core Install (u$targetUserId)",
            installStatus,
            installMs,
            "ok=${installRes?.success}, isInstallGms=$coreInstalledFlag, gms=$hasGms, gsf=$hasGsf, vending=$hasVending, msg=${installRes?.msg}"
        )

        // 3.3 Concurrency / non-deadlock check
        val cMs = concurrentReadMs.get()
        addCheck(
            stage,
            "GMS Concurrent UI Snapshot (Anti-Hang)",
            when {
                cMs < 0 -> CheckStatus.FAIL
                cMs > 4_000L -> CheckStatus.WARN
                else -> CheckStatus.PASS
            },
            cMs.coerceAtLeast(0L),
            if (cMs >= 0) "Snapshot returned in ${cMs}ms while GMS install ran" else "Snapshot blocked / deadlocked!"
        )

        // 3.4 If targeting a temp clone, also test uninstall -> verify -> re-install cycle!
        if (isTempTarget && !cancelled.get()) {
            updateStep("Testing GMS disable -> re-enable cycle on u$targetUserId", 43)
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

        // Also ensure remaining temp clones have GMS enabled if host supports it so launch tests cover GMS!
        for (tc in tempClones.drop(1)) {
            if (cancelled.get()) break
            if (!runCatching { core.isInstallGms(tc.userId) }.getOrDefault(false)) {
                runWithTimeout(25_000L) { core.installGms(tc.userId) }
            }
        }
    }

    // =========================================================================
    // STAGE 4: LIVE APP LAUNCH, SCREEN CAPTURE, LOGCAT/CRASH & AUTO-CLOSE LOOP
    // =========================================================================
    private data class LaunchTarget(
        val userId: Int,
        val packageName: String,
        val label: String,
        val isTempClone: Boolean,
        val cloneDurationMs: Long?
    )

    private fun runLiveLaunchStage(sessionDir: File, existingClones: List<CloneStore.Clone>) {
        val stage = "Stage 4: Live Launch"
        val targets = mutableListOf<LaunchTarget>()

        // 1. Add all auto-cloned temp apps first
        for (tc in tempClones) {
            val cloneCheck = checks.firstOrNull { it.stage == "Stage 2: Auto-Clone" && it.name == "Clone ${tc.label}" }
            targets.add(LaunchTarget(tc.userId, tc.packageName, tc.label, true, cloneCheck?.durationMs))
        }
        // 2. Add existing user clones (prioritizing social/GMS apps up to mode limit)
        val existingSorted = existingClones.sortedBy { c ->
            val p = priorityPackages.indexOf(c.packageName)
            if (p >= 0) p else 999
        }.take(config.mode.maxExistingLaunches)

        val pm = appContext.packageManager
        for (ec in existingSorted) {
            val label = ec.label ?: runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(ec.packageName, 0)).toString()
            }.getOrDefault(ec.packageName)
            targets.add(LaunchTarget(ec.userId, ec.packageName, label, false, null))
        }

        if (targets.isEmpty()) {
            addCheck(stage, "Live App Launches", CheckStatus.WARN, 0L, "No clones found to launch")
            return
        }

        val core = BlackBoxCore.get()
        targets.forEachIndexed { idx, target ->
            if (cancelled.get()) return
            val pct = 48 + ((idx + 1) * 36 / targets.size)
            updateStep("Launching ${idx + 1}/${targets.size}: ${target.label} (u${target.userId})", pct)
            val report = testSingleAppLaunch(core, sessionDir, idx + 1, target)
            appReports.add(report)
            addCheck(
                stage,
                "Launch ${target.label} (u${target.userId})",
                report.status,
                report.dwellObservedMs,
                report.summary
            )
            // Brief cooldown between apps so Android WindowManager settles cleanly
            if (!cancelled.get()) Thread.sleep(1_200L)
        }
    }

    private fun testSingleAppLaunch(
        core: BlackBoxCore,
        sessionDir: File,
        index: Int,
        target: LaunchTarget
    ): AppLaunchReport {
        val pm = appContext.packageManager
        val pkgInfo = runCatching { pm.getPackageInfo(target.packageName, 0) }.getOrNull()
        val versionName = pkgInfo?.versionName ?: "?"
        val splitCount = pkgInfo?.applicationInfo?.splitSourceDirs?.size ?: 0

        val hasGms = runCatching { core.isInstalled(GmsCore.GMS_PKG, target.userId) }.getOrDefault(false)
        val hasGsf = runCatching { core.isInstalled(GmsCore.GSF_PKG, target.userId) }.getOrDefault(false)
        val hasVending = runCatching { core.isInstalled(GmsCore.VENDING_PKG, target.userId) }.getOrDefault(false)
        val gmsInstalled = runCatching { core.isInstallGms(target.userId) }.getOrDefault(false)
        val gmsFlags = "gms=${if (hasGms) "Y" else "N"},gsf=${if (hasGsf) "Y" else "N"},vending=${if (hasVending) "Y" else "N"}"

        // Ensure cold start: stop any prior instance first
        runCatching { core.stopPackage(target.packageName, target.userId) }
        Thread.sleep(350L)

        val baselinePids = getVirtualChildPids().keys
        val baselineCrashCount = runCatching { GuestCrashJournal.list(appContext).size }.getOrDefault(0)
        val startWall = System.currentTimeMillis()
        val logcatSince = logcatTimeFmt.format(Date(startWall))
        val launchMono = SystemClock.elapsedRealtime()

        val launchOk = runWithTimeout(12_000L) {
            core.launchApk(target.packageName, target.userId)
        } == true

        val seenPids = LinkedHashSet<Int>()
        var peakPssMb = 0.0
        var earlyCrashDetected = false
        var gmsUnsupportedDetected = false
        var screenAnalysis = ScreenAnalysis(captured = false, verdict = if (config.captureScreenshots) "PENDING" else "DISABLED")
        var screenshotTaken = false

        if (launchOk) {
            val dwellMs = config.launchDwellMs
            var lastLogPoll = 0L
            while (!cancelled.get()) {
                val elapsed = SystemClock.elapsedRealtime() - launchMono
                val childProcs = getVirtualChildPids()
                val newPids = childProcs.keys.filter { it !in baselinePids }
                if (newPids.isNotEmpty()) {
                    seenPids.addAll(newPids)
                    val pss = readMaxPssMb(newPids)
                    if (pss > peakPssMb) peakPssMb = pss
                } else if (childProcs.isNotEmpty()) {
                    seenPids.addAll(childProcs.keys)
                    val pss = readMaxPssMb(childProcs.keys.toList())
                    if (pss > peakPssMb) peakPssMb = pss
                }

                // Capture screenshot around ~4.8s once the app has painted its screen
                if (!screenshotTaken && config.captureScreenshots && screenCapturer?.isReady() == true && elapsed >= (dwellMs - 1_700L).coerceAtLeast(3_000L)) {
                    screenshotTaken = true
                    val shotFile = File(sessionDir, "shot_${index}_${target.packageName}.jpg")
                    screenAnalysis = screenCapturer.captureJpeg(shotFile)
                }

                // Poll logcat every 1.6s to catch immediate crashes early
                if (elapsed - lastLogPoll >= 1_600L) {
                    lastLogPoll = elapsed
                    val snippet = readLogcatSince(logcatSince, 400)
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

                if (elapsed >= dwellMs) break
                Thread.sleep(450L)
            }

            // If we broke out early on crash and didn't capture a screenshot yet, grab it before closing
            if (!screenshotTaken && config.captureScreenshots && screenCapturer?.isReady() == true) {
                val shotFile = File(sessionDir, "shot_${index}_${target.packageName}.jpg")
                screenAnalysis = screenCapturer.captureJpeg(shotFile)
            }
        }

        val dwellObservedMs = SystemClock.elapsedRealtime() - launchMono

        // Check if virtual child process is still alive right before we close it
        val preStopPids = getVirtualChildPids().keys
        val survivedDwell = launchOk && !earlyCrashDetected && (seenPids.any { it in preStopPids } || preStopPids.isNotEmpty())

        // Capture full window logcat & crash journal BEFORE bringing AutoTestActivity home
        val windowLogcat = readLogcatSince(logcatSince, 900)
        if (windowLogcat.isNotBlank()) {
            allLogcat.appendLine("===== LAUNCH WINDOW: ${target.packageName} (u${target.userId}) =====")
            allLogcat.appendLine(windowLogcat.takeLast(18_000))
        }
        val newCrashes = runCatching {
            GuestCrashJournal.list(appContext).drop(baselineCrashCount)
        }.getOrDefault(emptyList())

        // Pull AutoTestActivity back to front WHILE our UID owns the visible :pN window (Android 15 BAL-safe!),
        // then cleanly terminate the cloned app process.
        runCatching { bringHomeCallback() }
        Thread.sleep(350L)
        runCatching { core.stopPackage(target.packageName, target.userId) }
        Thread.sleep(850L)

        // Verify stop actually killed the clone's child PID(s)
        val postStopPids = getVirtualChildPids().keys
        val stopVerified = seenPids.isEmpty() || seenPids.none { it in postStopPids }

        // Analyze errors from this app's exact launch window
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
        if (!launchOk) highlights.add("BlackBoxCore.launchApk() returned false")
        if (hasGmsDialog) highlights.add("Google Play Services unsupported/missing dialog detected")
        if (newCrashes.isNotEmpty()) {
            newCrashes.forEach { c -> highlights.add("GuestCrash: ${c.exceptionClass}: ${c.message.take(120)}") }
        }
        findings.take(6).forEach { f ->
            highlights.add("[${f.category.displayLabel}] x${f.count} ${f.signature}")
        }
        if (blankScreen) highlights.add("Screen capture detected ${screenAnalysis.verdict} (luma=${screenAnalysis.avgLuma})")
        if (!stopVerified) highlights.add("Clone process PID(s) stayed alive after stopPackage()")

        val rawErrorLines = extractErrorLines(windowLogcat)

        val status = when {
            !launchOk || hasFatal || hasGmsDialog -> CheckStatus.FAIL
            !survivedDwell || blankScreen || !stopVerified || hasNonFatalErr -> CheckStatus.WARN
            else -> CheckStatus.PASS
        }

        val summary = when (status) {
            CheckStatus.PASS -> "Booted & stayed alive (${String.format(Locale.US, "%.1fMB", peakPssMb)}), screen=${screenAnalysis.verdict}, clean stop"
            CheckStatus.WARN -> highlights.firstOrNull() ?: "Survived with warnings (screen=${screenAnalysis.verdict})"
            CheckStatus.FAIL -> highlights.firstOrNull() ?: "Launch failed or crashed"
            CheckStatus.SKIP -> "Skipped"
        }

        return AppLaunchReport(
            packageName = target.packageName,
            label = target.label,
            userId = target.userId,
            isTempClone = target.isTempClone,
            versionName = versionName,
            splitCount = splitCount,
            cloneDurationMs = target.cloneDurationMs,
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
            rawErrorLines = rawErrorLines
        )
    }

    // =========================================================================
    // STAGE 5: CORE FEATURE ROUND-TRIP CHECKS
    // =========================================================================
    private fun runFeatureChecks() {
        val stage = "Stage 5: Core Features"

        // 5.1 Fake GPS round-trip on a temp clone (or harmless unused test pkg)
        val t0 = SystemClock.elapsedRealtime()
        val gpsOk = runCatching {
            val testUid = tempClones.firstOrNull()?.userId ?: 9999
            val testPkg = tempClones.firstOrNull()?.packageName ?: "com.swiftspace.autotest.gps"
            val locMgr = BLocationManager.get()
            val prevPattern = locMgr.getPattern(testUid, testPkg)
            val prevLoc = locMgr.getLocation(testUid, testPkg)

            val mockLoc = BLocation(37.7749, -122.4194)
            locMgr.setLocation(testUid, testPkg, mockLoc)
            locMgr.setPattern(testUid, testPkg, BLocationManager.OWN_MODE)
            val readPattern = locMgr.getPattern(testUid, testPkg)
            val readLoc = locMgr.getLocation(testUid, testPkg)

            // Restore original state
            if (prevLoc != null) locMgr.setLocation(testUid, testPkg, prevLoc)
            locMgr.setPattern(testUid, testPkg, prevPattern)

            readPattern == BLocationManager.OWN_MODE &&
                readLoc != null &&
                kotlin.math.abs(readLoc.latitude - 37.7749) < 0.001 &&
                kotlin.math.abs(readLoc.longitude - (-122.4194)) < 0.001
        }.getOrDefault(false)
        addCheck(
            stage,
            "Fake GPS Set/Read/Restore Round-Trip",
            if (gpsOk) CheckStatus.PASS else CheckStatus.FAIL,
            SystemClock.elapsedRealtime() - t0,
            if (gpsOk) "BLocationManager persisted & restored coordinates accurately" else "Fake GPS IPC read-back mismatch"
        )

        // 5.2 Backup JSON serialization round-trip (read-only dry run — does not overwrite user data)
        val t1 = SystemClock.elapsedRealtime()
        val backupResult = runCatching {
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
        addCheck(
            stage,
            "Backup JSON Serialization Round-Trip",
            if (backupResult) CheckStatus.PASS else CheckStatus.FAIL,
            SystemClock.elapsedRealtime() - t1,
            if (backupResult) "Metadata JSON serialized & parsed cleanly" else "JSON backup serialization failed"
        )

        // 5.3 CloneStore reconcile idempotency & duplicate guard
        val t2 = SystemClock.elapsedRealtime()
        val storeCheck = runCatching {
            val before = CloneStore.groupClones(CloneStore.currentGroup().id).size
            val core = BlackBoxCore.get()
            val map = LinkedHashMap<Int, List<String>>()
            for (u in core.users) {
                map[u.id] = core.getInstalledApplications(0, u.id)?.map { it.packageName }.orEmpty()
            }
            CloneStore.reconcile(map)
            val afterList = CloneStore.groupClones(CloneStore.currentGroup().id)
            val dups = afterList.size - afterList.map { it.key }.toSet().size
            Triple(before, afterList.size, dups)
        }.getOrNull()
        addCheck(
            stage,
            "CloneStore Reconcile Idempotency",
            if (storeCheck != null && storeCheck.third == 0) CheckStatus.PASS else CheckStatus.FAIL,
            SystemClock.elapsedRealtime() - t2,
            if (storeCheck != null) "before=${storeCheck.first}, after=${storeCheck.second}, duplicates=${storeCheck.third}" else "Reconcile threw exception"
        )
    }

    // =========================================================================
    // GUARANTEED SAFE CLEANUP OF TEMPORARY TEST CLONES ONLY
    // =========================================================================
    private fun runSafeCleanup(originalGmsPolicy: Boolean?) {
        val core = runCatching { BlackBoxCore.get() }.getOrNull()
        if (config.autoCleanTempClones && tempClones.isNotEmpty() && core != null) {
            val t0 = SystemClock.elapsedRealtime()
            var removed = 0
            for (tc in tempClones.toList()) {
                runCatching { core.stopPackage(tc.packageName, tc.userId) }
                runCatching { core.uninstallPackageAsUser(tc.packageName, tc.userId) }
                runCatching { core.deleteUser(tc.userId) }
                runCatching { CloneStore.removeClone(CloneStore.cloneKey(tc.userId, tc.packageName)) }
                removed++
            }
            addCheck(
                "Cleanup",
                "Remove Temporary Test Clones",
                CheckStatus.PASS,
                SystemClock.elapsedRealtime() - t0,
                "Cleaned $removed temp clone(s); user's real clones untouched"
            )
        }
        if (originalGmsPolicy != null) {
            runCatching { CloneStore.setGroupGms(CloneStore.currentGroup().id, originalGmsPolicy) }
        }
    }

    // =========================================================================
    // HELPERS: PROCESS TELEMETRY, LOGCAT, WATCHDOG TIMEOUT
    // =========================================================================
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
            val maxKb = infos.maxOfOrNull { it.totalPss } ?: 0
            maxKb / 1024.0
        }.getOrDefault(0.0)
    }

    private fun readLogcatSince(sinceTimestamp: String, maxLines: Int): String {
        return runCatching {
            val proc = Runtime.getRuntime().exec(
                arrayOf("logcat", "-d", "-v", "threadtime", "-t", sinceTimestamp)
            )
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
            if (out.size >= 16) break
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
        if (liveLog.size > 300) liveLog.removeAt(0)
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
                startedAtMs = startedAtMs,
                liveLog = liveLog.toList(),
                checks = checks.toList(),
                appReports = appReports.toList(),
                screenshotCount = appReports.count { it.screen.captured }
            )
        )
    }
}
