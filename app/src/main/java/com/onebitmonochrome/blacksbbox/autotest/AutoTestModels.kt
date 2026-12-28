package com.onebitmonochrome.blacksbbox.autotest

import java.io.File

enum class TestMode(val label: String, val maxNewClones: Int, val maxExistingLaunches: Int) {
    ALL_APPS("All Phone Apps (Every App)", Int.MAX_VALUE, Int.MAX_VALUE),
    DEEP("Deep (12 Apps + All Existing)", 12, Int.MAX_VALUE),
    QUICK("Quick (5 Apps + Existing)", 5, 5),
    EXISTING_ONLY("Existing Clones Only", 0, Int.MAX_VALUE)
}

enum class CheckStatus(val badge: String) {
    PASS("PASS"),
    WARN("WARN"),
    FAIL("FAIL"),
    SKIP("SKIP")
}

data class AutoTestConfig(
    val mode: TestMode = TestMode.ALL_APPS,
    val captureScreenshots: Boolean = true,
    val testGmsCycle: Boolean = true,
    val autoCleanTempClones: Boolean = true,
    val minDwellMs: Long = 2_200L,
    val maxDwellMs: Long = 4_500L,
    val waveSize: Int = 5
)

data class CheckResult(
    val stage: String,
    val name: String,
    val status: CheckStatus,
    val durationMs: Long,
    val detail: String
)

data class ScreenAnalysis(
    val captured: Boolean,
    val file: File? = null,
    val verdict: String = "NOT_CAPTURED",
    val avgLuma: Int = -1,
    val variance: Double = 0.0,
    val width: Int = 0,
    val height: Int = 0
)

data class AppLaunchReport(
    val packageName: String,
    val label: String,
    val userId: Int,
    val isTempClone: Boolean,
    val versionName: String,
    val splitCount: Int,
    val cloneDurationMs: Long?,
    val gmsInstalled: Boolean,
    val gmsCoreFlags: String,
    val launchReturned: Boolean,
    val survivedDwell: Boolean,
    val dwellObservedMs: Long,
    val detectedPids: List<Int>,
    val peakPssMb: Double,
    val stopVerified: Boolean,
    val screen: ScreenAnalysis,
    val status: CheckStatus,
    val summary: String,
    val errorHighlights: List<String>,
    val rawErrorLines: List<String>
)

data class AutoTestProgress(
    val running: Boolean = false,
    val cancelled: Boolean = false,
    val completed: Boolean = false,
    val stageTitle: String = "",
    val stepDetail: String = "",
    val percent: Int = 0,
    val appsCompleted: Int = 0,
    val appsTotal: Int = 0,
    val startedAtMs: Long = 0L,
    val finishedAtMs: Long = 0L,
    val liveLog: List<String> = emptyList(),
    val checks: List<CheckResult> = emptyList(),
    val appReports: List<AppLaunchReport> = emptyList(),
    val reportText: String = "",
    val reportFile: File? = null,
    val zipFile: File? = null,
    val screenshotCount: Int = 0
) {
    val passCount: Int get() = checks.count { it.status == CheckStatus.PASS }
    val warnCount: Int get() = checks.count { it.status == CheckStatus.WARN }
    val failCount: Int get() = checks.count { it.status == CheckStatus.FAIL }
    val appsPassed: Int get() = appReports.count { it.status == CheckStatus.PASS }
    val appsWarned: Int get() = appReports.count { it.status == CheckStatus.WARN }
    val appsFailed: Int get() = appReports.count { it.status == CheckStatus.FAIL }
    val totalScored: Int get() = passCount + warnCount + failCount
    val scorePercent: Int
        get() = if (totalScored == 0) 0 else ((passCount * 100.0 + warnCount * 50.0) / totalScored).toInt()
}
