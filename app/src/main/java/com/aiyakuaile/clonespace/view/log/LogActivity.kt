package com.aiyakuaile.clonespace.view.log

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import com.aiyakuaile.clonespace.R
import com.aiyakuaile.clonespace.databinding.ActivityLogBinding
import com.aiyakuaile.clonespace.engine.core.log.CloneLog
import com.aiyakuaile.clonespace.util.inflate
import com.aiyakuaile.clonespace.util.toast
import com.aiyakuaile.clonespace.view.base.BaseActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Detail viewer for one saved log session of a clone. When the session
 * is the current one and the clone is running, refresh re-captures
 * logcat into it; older sessions are read as saved.
 */
class LogActivity : BaseActivity() {

    private val viewBinding: ActivityLogBinding by inflate()

    private var userId: Int = 0
    private var packageName: String = ""
    private var appName: String = ""
    private var sessionFileName: String = ""
    private var shellPackage: String = ""

    private enum class Filter { ALL, CRASH, ERROR }

    private var filter: Filter = Filter.ALL
    private var sessionText: String = ""
    private var crashText: String = ""
    private var running: Boolean = false
    private var isCurrentSession: Boolean = false
    private var loading: Boolean = false
    private var errorLines: List<Int> = emptyList()
    private var currentErrorPos: Int = -1
    private var renderGeneration: Int = 0
    private val searchHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var pendingSearch: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(viewBinding.root)
        userId = intent.getIntExtra(EXTRA_USER_ID, 0)
        packageName = intent.getStringExtra(EXTRA_PACKAGE) ?: ""
        appName = intent.getStringExtra(EXTRA_APP_NAME) ?: packageName
        sessionFileName = intent.getStringExtra(EXTRA_SESSION) ?: ""
        shellPackage = intent.getStringExtra(EXTRA_SHELL_PACKAGE) ?: ""
        initToolbar(viewBinding.toolbarLayout.toolbar, R.string.log_title, true)

        viewBinding.chipAll.setOnClickListener { setFilter(Filter.ALL) }
        viewBinding.chipCrash.setOnClickListener { setFilter(Filter.CRASH) }
        viewBinding.chipError.setOnClickListener { setFilter(Filter.ERROR) }
        viewBinding.btnRefresh.setOnClickListener { loadLogs() }
        viewBinding.btnCopy.setOnClickListener { copyLogs() }
        viewBinding.btnDownload.setOnClickListener { downloadLogs() }
        viewBinding.btnClear.setOnClickListener { clearLogs() }
        viewBinding.btnPrevError.setOnClickListener { jumpToError(-1) }
        viewBinding.btnNextError.setOnClickListener { jumpToError(1) }
        viewBinding.logSearch.addTextChangedListener(object : TextWatcher {
            // Searching must not yank the view to the bottom on each keystroke.
            override fun afterTextChanged(s: Editable?) {
                // Debounce: span building per keystroke would jank.
                pendingSearch?.let { searchHandler.removeCallbacks(it) }
                val task = Runnable {
                    currentErrorPos = -1
                    render(scrollToBottom = false)
                }
                pendingSearch = task
                searchHandler.postDelayed(task, 150)
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        filter = savedInstanceState?.getString(KEY_FILTER)
            ?.let { runCatching { Filter.valueOf(it) }.getOrNull() } ?: Filter.ALL
        setFilter(filter)
        loadLogs()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_FILTER, filter.name)
    }

    private fun setFilter(newFilter: Filter) {
        filter = newFilter
        currentErrorPos = -1
        val chips = mapOf(
            Filter.ALL to viewBinding.chipAll,
            Filter.CRASH to viewBinding.chipCrash,
            Filter.ERROR to viewBinding.chipError
        )
        for ((f, chip) in chips) {
            val selected = f == filter
            chip.setBackgroundResource(if (selected) R.drawable.bg_segment_selected else 0)
            chip.setTextColor(getColor(if (selected) R.color.white else R.color.primary_text))
            chip.typeface = if (selected) android.graphics.Typeface.DEFAULT_BOLD
            else android.graphics.Typeface.DEFAULT
        }
        render()
    }

    private fun loadLogs() {
        if (loading) return
        loading = true
        viewBinding.logStatus.text = getString(R.string.log_loading)
        thread {
            val isRunning = if (shellPackage.isEmpty()) {
                LogCapture.finalizeCurrentSession(userId, packageName)
            } else false
            val sessions = if (shellPackage.isEmpty()) {
                CloneLog.listSessions(userId, packageName)
            } else {
                ShellLogs.listSessions(this, shellPackage, packageName)
            }
            val session = sessions.firstOrNull { it.fileName == sessionFileName }
                ?: sessions.firstOrNull()
            val text = session?.let {
                if (shellPackage.isEmpty()) CloneLog.readFile(it.file)
                else ShellLogs.readSession(this, shellPackage, it.fileName)
            } ?: ""
            val findings = LogAnalyzer.analyze(text)
            runOnUiThread {
                loading = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (session != null) {
                    sessionFileName = session.fileName
                }
                isCurrentSession = session?.current == true
                running = isRunning && isCurrentSession
                sessionText = text
                crashText = extractCrashes(text)
                viewBinding.logStatus.text = when {
                    session == null -> getString(R.string.log_empty)
                    running -> getString(R.string.log_status_running)
                    isCurrentSession -> getString(R.string.log_status_stopped)
                    else -> getString(
                        R.string.log_session_saved_at,
                        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                            .format(Date(session.startTimeMillis))
                    )
                }
                showAnalysis(findings)
                render()
            }
        }
    }

    /** Automatic root-cause summary card at the top of the log page. */
    private fun showAnalysis(findings: List<LogAnalyzer.Finding>) {
        if (findings.isEmpty()) {
            viewBinding.logSummaryCard.visibility = View.GONE
            return
        }
        viewBinding.logSummaryCard.visibility = View.VISIBLE
        viewBinding.logSummaryText.text = findings.joinToString("\n") { f ->
            getString(
                R.string.log_analysis_line,
                getString(categoryTitle(f.category)),
                f.count,
                f.signature
            )
        }
    }

    private fun categoryTitle(category: LogAnalyzer.Category): Int = when (category) {
        LogAnalyzer.Category.FATAL_CRASH -> R.string.log_analysis_fatal
        LogAnalyzer.Category.SELF_FINISH -> R.string.log_analysis_self_finish
        LogAnalyzer.Category.SECURITY_DENIED -> R.string.log_analysis_security
        LogAnalyzer.Category.BIND_FAILURE -> R.string.log_analysis_bind
        LogAnalyzer.Category.PROVIDER_DENIED -> R.string.log_analysis_provider
        LogAnalyzer.Category.NATIVE_CRASH -> R.string.log_analysis_native
        LogAnalyzer.Category.ANR -> R.string.log_analysis_anr
        LogAnalyzer.Category.OTHER_ERROR -> R.string.log_analysis_other
    }

    /** Crash blocks (==== CRASH ... until the next section marker). */
    private fun extractCrashes(text: String): String {
        val result = StringBuilder()
        var inCrash = false
        for (line in text.lineSequence()) {
            when {
                line.startsWith("==== CRASH") -> {
                    inCrash = true
                    result.appendLine(line)
                }
                inCrash && (line.startsWith("---- ") || line.startsWith("# ")) ->
                    inCrash = false
                inCrash -> result.appendLine(line)
            }
        }
        return result.toString()
    }

    private fun visibleText(): String {
        val base = when (filter) {
            Filter.ALL -> sessionText
            Filter.CRASH -> crashText
            Filter.ERROR -> sessionText.lineSequence()
                .filter { isErrorLine(it) }
                .joinToString("\n")
        }
        val query = viewBinding.logSearch.text?.toString()?.trim().orEmpty()
        if (query.isEmpty()) return base
        return base.lineSequence()
            .filter { it.contains(query, ignoreCase = true) }
            .joinToString("\n")
    }

    private fun isErrorLine(line: String): Boolean {
        // threadtime: "MM-DD HH:MM:SS.mmm  pid  tid E Tag: ..."
        if (line.contains("==== CRASH")) return true
        val parts = line.trim().split(Regex("\\s+"), limit = 6)
        return parts.size >= 5 && (parts[4] == "E" || parts[4] == "F")
    }

    private fun render(scrollToBottom: Boolean = true) {
        val full = visibleText()
        // A long log in one TextView janks layout; show the newest
        // lines only. Copy/download still use the full text.
        val allLines = full.lineSequence().toList()
        val truncated = allLines.size > MAX_DISPLAY_LINES
        val displayLines = if (truncated) {
            listOf(getString(R.string.log_truncated, allLines.size - MAX_DISPLAY_LINES)) +
                allLines.takeLast(MAX_DISPLAY_LINES)
        } else {
            allLines
        }
        errorLines = LogHighlighter.errorLineIndexes(displayLines)
        if (currentErrorPos >= errorLines.size) currentErrorPos = -1
        updateErrorNav()
        viewBinding.logEmpty.visibility = if (full.isBlank()) View.VISIBLE else View.GONE
        val query = viewBinding.logSearch.text?.toString()?.trim().orEmpty()
        val palette = LogHighlighter.paletteFromColors(
            primary = getColor(R.color.primary_text),
            muted = getColor(R.color.log_muted),
            indigo = getColor(R.color.primary),
            error = getColor(R.color.danger),
            warn = getColor(R.color.log_warn),
            white = getColor(R.color.white)
        )
        val currentLine = errorLines.getOrNull(currentErrorPos) ?: -1
        val generation = ++renderGeneration
        thread {
            val spanned = LogHighlighter.build(
                displayLines, packageName, query, currentLine, palette
            )
            runOnUiThread {
                if (isFinishing || isDestroyed || generation != renderGeneration) {
                    return@runOnUiThread
                }
                viewBinding.logText.text = spanned
                if (scrollToBottom) {
                    viewBinding.logScroll.post {
                        viewBinding.logScroll.fullScroll(View.FOCUS_DOWN)
                    }
                }
            }
        }
    }

    private fun updateErrorNav() {
        val count = errorLines.size
        viewBinding.logErrorCount.text = when {
            count == 0 -> getString(R.string.log_no_errors)
            currentErrorPos >= 0 -> getString(
                R.string.log_error_position, currentErrorPos + 1, count
            )
            else -> getString(R.string.log_error_count, count)
        }
        val alpha = if (count == 0) 0.4f else 1f
        viewBinding.btnPrevError.alpha = alpha
        viewBinding.btnNextError.alpha = alpha
    }

    private fun jumpToError(direction: Int) {
        if (errorLines.isEmpty()) {
            toast(R.string.log_no_errors)
            return
        }
        currentErrorPos = when {
            currentErrorPos < 0 && direction > 0 -> 0
            currentErrorPos < 0 -> errorLines.lastIndex
            else -> (currentErrorPos + direction).mod(errorLines.size)
        }
        val targetLine = errorLines[currentErrorPos]
        updateErrorNav()
        // Rebuild spans so the current error line is highlighted, then
        // scroll it into view once the new text is laid out.
        render(scrollToBottom = false)
        viewBinding.logScroll.postDelayed({
            val layout = viewBinding.logText.layout ?: return@postDelayed
            if (targetLine > layout.lineCount - 1) return@postDelayed
            val y = layout.getLineTop(targetLine) + viewBinding.logText.top
            viewBinding.logScroll.smoothScrollTo(0, maxOf(0, y - 80))
        }, 120)
    }

    private fun copyLogs() {
        val text = visibleText()
        if (text.isBlank()) {
            toast(R.string.log_empty)
            return
        }
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        // Clipboard transactions fail silently on very large text; cap it.
        val capped = if (text.length > MAX_COPY_CHARS) {
            text.substring(text.length - MAX_COPY_CHARS)
        } else {
            text
        }
        clipboard.setPrimaryClip(ClipData.newPlainText(appName, capped))
        toast(R.string.log_copied)
    }

    /**
     * Save the full session log to the public Downloads folder via
     * MediaStore (no storage permission needed on Android 13+).
     */
    private fun downloadLogs() {
        if (sessionText.isBlank()) {
            toast(R.string.log_empty)
            return
        }
        val text = buildString {
            appendLine("$appName ($packageName) space ${userId + 1} session $sessionFileName")
            append(sessionText)
        }
        val sessionBase = sessionFileName.removeSuffix(".log")
            .ifEmpty { SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) }
        val fileName = "${packageName}_space${userId + 1}_$sessionBase.log"
        thread {
            var uri: android.net.Uri? = null
            try {
                val resolver = contentResolver
                val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
                // Avoid overwriting an earlier download of the same
                // session: append _1, _2, ... until the name is free.
                var displayName = fileName
                var suffix = 1
                while (downloadExists(displayName)) {
                    displayName = fileName.removeSuffix(".log") + "_${suffix++}.log"
                }
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                    put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS
                    )
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                uri = resolver.insert(collection, values)
                    ?: throw IllegalStateException("insert returned null")
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(text.toByteArray(Charsets.UTF_8))
                } ?: throw IllegalStateException("openOutputStream returned null")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    toast(getString(R.string.log_download_saved, displayName))
                }
            } catch (e: Exception) {
                // Don't leave a half-written pending entry behind.
                uri?.let { runCatching { contentResolver.delete(it, null, null) } }
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    toast(R.string.log_download_failed)
                }
            }
        }
    }

    private fun downloadExists(displayName: String): Boolean {
        return contentResolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Downloads._ID),
            "${MediaStore.Downloads.DISPLAY_NAME} = ?",
            arrayOf(displayName),
            null
        )?.use { it.moveToFirst() } ?: false
    }

    /** Clear button now deletes this saved session. */
    private fun clearLogs() {
        if (sessionText.isBlank() || sessionFileName.isEmpty()) {
            toast(R.string.log_empty)
            return
        }
        com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle(R.string.log_delete_session)
            .setMessage(R.string.log_delete_this_session_confirm)
            .setPositiveButton(R.string.done) { _, _ -> doDeleteSession() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun doDeleteSession() {
        thread {
            val deleted = if (shellPackage.isEmpty()) {
                CloneLog.deleteSession(userId, packageName, sessionFileName)
            } else {
                ShellLogs.deleteSession(this@LogActivity, shellPackage, sessionFileName)
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                toast(
                    if (deleted) R.string.log_session_deleted
                    else R.string.log_delete_failed
                )
                if (deleted) finish()
            }
        }
    }

    companion object {
        private const val EXTRA_USER_ID = "userID"
        private const val EXTRA_PACKAGE = "packageName"
        private const val EXTRA_APP_NAME = "appName"
        private const val EXTRA_SESSION = "sessionFileName"
        private const val EXTRA_SHELL_PACKAGE = "shellPackage"
        private const val KEY_FILTER = "filter"
        private const val MAX_DISPLAY_LINES = 1000
        private const val MAX_COPY_CHARS = 200_000

        fun start(
            context: Context, userId: Int, packageName: String,
            appName: String, sessionFileName: String = "",
            shellPackage: String = ""
        ) {
            val intent = Intent(context, LogActivity::class.java).apply {
                putExtra(EXTRA_USER_ID, userId)
                putExtra(EXTRA_PACKAGE, packageName)
                putExtra(EXTRA_APP_NAME, appName)
                putExtra(EXTRA_SESSION, sessionFileName)
                putExtra(EXTRA_SHELL_PACKAGE, shellPackage)
            }
            context.startActivity(intent)
        }
    }
}
