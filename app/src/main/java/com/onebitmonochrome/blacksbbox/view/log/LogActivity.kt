package com.onebitmonochrome.blacksbbox.view.log

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.databinding.ActivityLogBinding
import com.onebitmonochrome.blacksbbox.util.ExpressiveMotion
import com.onebitmonochrome.blacksbbox.util.inflate
import com.onebitmonochrome.blacksbbox.util.toast
import com.onebitmonochrome.blacksbbox.view.base.BaseActivity
import top.niunaijun.blackbox.utils.FileLog
import kotlin.concurrent.thread

/**
 * In-app Engine Log Viewer & Automatic Crash Analyzer (ported from SiloSpace, reading Mikan FileLog + logcat).
 */
class LogActivity : BaseActivity() {

    private val binding: ActivityLogBinding by inflate()
    private var fullText: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        initToolbar(binding.toolbarLayout.toolbar, R.string.log_viewer_title, showBack = true)

        val baseBottom = (binding.bottomActions.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin
        ViewCompat.setOnApplyWindowInsetsListener(binding.logRoot) { _, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            binding.bottomActions.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = baseBottom + nav.bottom
            }
            insets
        }
        ViewCompat.requestApplyInsets(binding.logRoot)

        binding.filterInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                applyFilter(s?.toString().orEmpty())
            }
        })

        binding.btnRefreshLog.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.92f)
            loadLogs()
        }

        binding.btnCopyLog.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.92f)
            val text = binding.logContent.text?.toString().orEmpty()
            if (text.isNotEmpty()) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("SwiftSpace Logs", text))
                toast(R.string.self_check_copied)
            }
        }

        loadLogs()
    }

    private fun loadLogs() {
        binding.findingsText.text = getString(R.string.self_check_running)
        binding.logContent.text = getString(R.string.self_check_running)
        thread {
            val sb = StringBuilder()
            val engineFiles = runCatching {
                FileLog.getLogDir(this).listFiles()
                    ?.sortedByDescending { it.lastModified() }
                    .orEmpty()
            }.getOrDefault(emptyList())

            for (file in engineFiles.take(3)) {
                sb.appendLine("=== ENGINE LOG: ${file.name} ===")
                runCatching {
                    val content = file.readText()
                    sb.appendLine(if (content.length > 40_000) content.takeLast(40_000) else content)
                }
            }

            runCatching {
                sb.appendLine("=== RECENT LOGCAT ===")
                val process = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "250", "-v", "time"))
                val out = process.inputStream.bufferedReader().use { it.readText() }
                sb.appendLine(out)
            }

            val raw = sb.toString()
            val summary = LogAnalyzer.summarizeText(raw)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                fullText = raw
                binding.findingsText.text = summary
                applyFilter(binding.filterInput.text?.toString().orEmpty())
            }
        }
    }

    private fun applyFilter(query: String) {
        val q = query.trim()
        if (q.isEmpty()) {
            binding.logContent.text = fullText.ifBlank { getString(R.string.log_empty) }
            return
        }
        val filtered = fullText.lineSequence()
            .filter { it.contains(q, ignoreCase = true) }
            .joinToString("\n")
        binding.logContent.text = filtered.ifBlank { getString(R.string.log_filter_no_match) }
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, LogActivity::class.java))
        }
    }
}
