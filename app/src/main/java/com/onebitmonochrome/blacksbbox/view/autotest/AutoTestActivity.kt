package com.onebitmonochrome.blacksbbox.view.autotest

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.autotest.AutoTestConfig
import com.onebitmonochrome.blacksbbox.autotest.AutoTestProgress
import com.onebitmonochrome.blacksbbox.autotest.AutoTestService
import com.onebitmonochrome.blacksbbox.autotest.TestMode
import com.onebitmonochrome.blacksbbox.databinding.ActivityAutoTestBinding
import com.onebitmonochrome.blacksbbox.util.ExpressiveMotion
import com.onebitmonochrome.blacksbbox.util.inflate
import com.onebitmonochrome.blacksbbox.util.toast
import com.onebitmonochrome.blacksbbox.view.base.BaseActivity
import java.io.File
import java.util.Locale

class AutoTestActivity : BaseActivity() {

    private val binding: ActivityAutoTestBinding by inflate()
    private var pendingConfig: AutoTestConfig? = null
    private var latestProgress: AutoTestProgress = AutoTestProgress()

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val cfg = pendingConfig ?: currentConfig()
        pendingConfig = null
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            AutoTestService.start(this, cfg, result.resultCode, result.data)
        } else {
            toast(R.string.auto_test_capture_fallback)
            AutoTestService.start(this, cfg.copy(captureScreenshots = false))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        initToolbar(binding.toolbarLayout.toolbar, R.string.auto_test_title, showBack = true)

        val baseBottom = (binding.bottomActions.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin
        ViewCompat.setOnApplyWindowInsetsListener(binding.autoTestRoot) { _, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            binding.bottomActions.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = baseBottom + nav.bottom
            }
            binding.scrollView.setPadding(
                binding.scrollView.paddingLeft,
                binding.scrollView.paddingTop,
                binding.scrollView.paddingRight,
                nav.bottom + 12
            )
            insets
        }
        ViewCompat.requestApplyInsets(binding.autoTestRoot)

        binding.btnStartTest.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.96f) {
                launchAutoTest()
            }
        }

        binding.btnStopTest.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.96f) {
                AutoTestService.stop(this)
                toast(R.string.auto_test_stopping)
            }
        }

        binding.btnCopyReport.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.94f)
            val text = latestProgress.reportText
            if (text.isNotEmpty()) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("SwiftSpace Auto-Test Report", text))
                toast(R.string.self_check_copied)
            }
        }

        binding.btnShareReport.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.94f)
            val file = latestProgress.reportFile
            if (file != null && file.exists()) {
                shareFile(file, "text/plain", "SwiftSpace Auto-Test Report")
            } else if (latestProgress.reportText.isNotEmpty()) {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "SwiftSpace Auto-Test Report")
                    putExtra(Intent.EXTRA_TEXT, latestProgress.reportText)
                }
                startActivity(Intent.createChooser(intent, getString(R.string.auto_test_share_txt)))
            }
        }

        binding.btnShareZip.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.94f)
            val zip = latestProgress.zipFile
            if (zip != null && zip.exists()) {
                shareFile(zip, "application/zip", "SwiftSpace Auto-Test Bundle (Report + Screenshots + Logs)")
            } else {
                toast(R.string.auto_test_zip_unavailable)
            }
        }

        AutoTestService.progressLiveData.observe(this) { state ->
            latestProgress = state
            renderState(state)
        }
    }

    private fun currentConfig(): AutoTestConfig {
        val mode = when (binding.modeChipGroup.checkedChipId) {
            R.id.chipDeep -> TestMode.DEEP
            R.id.chipQuick -> TestMode.QUICK
            R.id.chipExisting -> TestMode.EXISTING_ONLY
            else -> TestMode.ALL_APPS
        }
        return AutoTestConfig(
            mode = mode,
            captureScreenshots = binding.switchScreenshots.isChecked,
            testGmsCycle = binding.switchGms.isChecked,
            autoCleanTempClones = binding.switchAutoClean.isChecked
        )
    }

    private fun launchAutoTest() {
        if (AutoTestService.isRunning()) return
        val cfg = currentConfig()
        if (cfg.captureScreenshots) {
            pendingConfig = cfg
            val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            runCatching {
                screenCaptureLauncher.launch(mpm.createScreenCaptureIntent())
            }.onFailure {
                pendingConfig = null
                AutoTestService.start(this, cfg.copy(captureScreenshots = false))
            }
        } else {
            AutoTestService.start(this, cfg)
        }
    }

    private fun renderState(state: AutoTestProgress) {
        val running = state.running
        binding.btnStartTest.isEnabled = !running
        binding.chipAllApps.isEnabled = !running
        binding.chipQuick.isEnabled = !running
        binding.chipDeep.isEnabled = !running
        binding.chipExisting.isEnabled = !running
        binding.switchScreenshots.isEnabled = !running
        binding.switchGms.isEnabled = !running
        binding.switchAutoClean.isEnabled = !running

        binding.progressCard.visibility = if (running) View.VISIBLE else View.GONE
        if (running) {
            binding.stageTitle.text = state.stageTitle
            binding.stepDetail.text = state.stepDetail
            binding.percentBadge.text = "${state.percent}%"
            binding.progressBar.setProgressCompat(state.percent.coerceIn(0, 100), true)
            binding.liveStats.text = if (state.appsTotal > 0) {
                "Apps ${state.appsCompleted}/${state.appsTotal} · PASS ${state.appsPassed} · WARN ${state.appsWarned} · FAIL ${state.appsFailed} · Shots ${state.screenshotCount}"
            } else {
                "Checks: PASS ${state.passCount} · WARN ${state.warnCount} · FAIL ${state.failCount}"
            }
        }

        val showScore = state.completed && !running
        binding.scoreCard.visibility = if (showScore) View.VISIBLE else View.GONE
        binding.bottomActions.visibility = if (showScore && state.reportText.isNotEmpty()) View.VISIBLE else View.GONE
        binding.btnShareZip.isEnabled = state.zipFile?.exists() == true

        if (showScore) {
            val durSec = ((state.finishedAtMs - state.startedAtMs).coerceAtLeast(0L)) / 1000.0
            binding.scoreTitle.text = getString(R.string.auto_test_score_fmt, state.scorePercent)
            binding.scoreDuration.text = String.format(Locale.US, "%.1fs", durSec)
            binding.scoreBreakdown.text = getString(
                R.string.auto_test_breakdown_fmt,
                state.passCount,
                state.warnCount,
                state.failCount,
                state.appReports.size,
                state.screenshotCount
            )
            binding.btnStartTest.setText(R.string.auto_test_rerun)
        } else if (!running) {
            binding.btnStartTest.setText(R.string.auto_test_start)
        }

        val showOutput = running || state.completed
        binding.outputCard.visibility = if (showOutput) View.VISIBLE else View.GONE
        if (running) {
            binding.outputHeader.setText(R.string.auto_test_live_console)
            binding.outputText.text = state.liveLog.joinToString("\n")
        } else if (state.completed) {
            binding.outputHeader.setText(R.string.auto_test_report_header)
            binding.outputText.text = state.reportText
        }
    }

    private fun shareFile(file: File, mimeType: String, subject: String) {
        val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, subject))
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, AutoTestActivity::class.java))
        }

        fun bringToFrontIntent(context: Context): Intent {
            return Intent(context, AutoTestActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
        }
    }
}
