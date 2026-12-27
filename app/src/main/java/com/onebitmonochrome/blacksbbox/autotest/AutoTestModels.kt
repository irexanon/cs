package com.onebitmonochrome.blacksbbox.autotest

import java.io.File

enum class TestMode(val label: String, val maxNewClones: Int, val maxExistingLaunches: Int) {
    QUICK("Quick (3 new + up to 4 existing)", 3, 4),
    DEEP("Deep (6 new + all existing)", 6, 15),
    EXISTING_ONLY("Existing Clones Only", 0, 15)
}

enum class CheckStatus(val badge: String) {
    PASS("PASS"),
    WARN("WARN"),
    FAIL("FAIL"),
    SKIP("SKIP")
}

data class AutoTestConfig(
    val mode: TestMode = TestMode.QUICK,
    val captureScreenshots: Boolean = true,
    val testGmsCycle: Boolean = true,
    val autoCleanTempClones: Boolean = true,
    val launchDwellMs: Long = 6_500L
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
    val totalScored: Int get() = passCount + warnCount + failCount
    val scorePercent: Int
        get() = if (totalScored == 0) 0 else ((passCount * 100.0 + warnCount * 50.0) / totalScored).toInt()
}
