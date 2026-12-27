package com.onebitmonochrome.blacksbbox.view.log

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.data.CloneStore
import com.onebitmonochrome.blacksbbox.databinding.ActivityLogBinding
import com.onebitmonochrome.blacksbbox.databinding.ItemLogEntryBinding
import com.onebitmonochrome.blacksbbox.databinding.ItemLogFindingBinding
import com.onebitmonochrome.blacksbbox.util.ExpressiveMotion
import com.onebitmonochrome.blacksbbox.util.GuestCrashJournal
import com.onebitmonochrome.blacksbbox.util.GuestCrashRedactor
import com.onebitmonochrome.blacksbbox.util.inflate
import com.onebitmonochrome.blacksbbox.util.toast
import com.onebitmonochrome.blacksbbox.view.base.BaseActivity
import top.niunaijun.blackbox.core.GmsCore
import top.niunaijun.blackbox.utils.FileLog
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Rebuilt Material 3 Expressive Log Viewer with:
 * - Per-app log fetcher (All, Host, GMS, Play Store, and every cloned app!)
 * - Findings cards with plain-English explanations
 * - Structured RecyclerView entries (no accidental text selection while scrolling)
 * - Clean Raw view + SAF Export + Share + Copy
 */
class LogActivity : BaseActivity() {

    private val binding: ActivityLogBinding by inflate()

    private enum class Tab { FINDINGS, ENTRIES, RAW }
    private var currentTab: Tab = Tab.FINDINGS
    private var errorsOnly: Boolean = false

    private data class AppFilter(val id: String, val label: String, val matchTerms: List<String>)
    private data class LogEntry(
        val time: String,
        val pid: String,
        val level: String,
        val tag: String,
        val message: String,
        val raw: String
    )

    private var appFilters: List<AppFilter> = emptyList()
    private var selectedFilterId: String = FILTER_ALL
    private var allEntries: List<LogEntry> = emptyList()
    private var fullRawText: String = ""
    private var currentFilteredText: String = ""

    private val entryAdapter = LogEntryAdapter { entry ->
        copyToClipboard("SwiftSpace Log Line", entry.raw)
    }

    private val exportLogLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(GuestCrashRedactor.redact(currentFilteredText.ifBlank { fullRawText }).toByteArray(Charsets.UTF_8))
            }
            toast(R.string.log_export_done)
        }.onFailure {
            toast(R.string.share_logs_failed)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)

        val initialPkg = intent.getStringExtra(EXTRA_PACKAGE)?.takeIf { it.isNotBlank() }
        val initialLabel = intent.getStringExtra(EXTRA_LABEL)?.takeIf { it.isNotBlank() }
        initToolbar(binding.toolbarLayout.toolbar, R.string.log_viewer_title, showBack = true)
        if (initialLabel != null) {
            binding.toolbarLayout.toolbar.title = getString(R.string.log_viewer_app_title, initialLabel)
        }

        val baseBottom = (binding.bottomActions.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin
        ViewCompat.setOnApplyWindowInsetsListener(binding.logRoot) { _, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            binding.bottomActions.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = baseBottom + nav.bottom
            }
            insets
        }
        ViewCompat.requestApplyInsets(binding.logRoot)

        buildAppFilterChips(initialPkg, initialLabel)

        binding.logsRecycler.layoutManager = LinearLayoutManager(this)
        binding.logsRecycler.adapter = entryAdapter

        binding.tabFindings.setOnClickListener { switchTab(Tab.FINDINGS) }
        binding.tabEntries.setOnClickListener { switchTab(Tab.ENTRIES) }
        binding.tabRaw.setOnClickListener { switchTab(Tab.RAW) }

        binding.btnErrorsOnly.setOnClickListener {
            errorsOnly = !errorsOnly
            updateErrorsOnlyButton()
            applyFilters()
        }
        updateErrorsOnlyButton()

        binding.filterInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                applyFilters()
            }
        })

        binding.btnRefreshLog.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.92f)
            loadLogs()
        }
        binding.btnExportLog.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.92f)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            val slug = selectedFilterId.replace(Regex("[^a-zA-Z0-9_]"), "_").take(24)
            exportLogLauncher.launch("swiftspace_${slug}_$stamp.txt")
        }
        binding.btnCopyLog.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.92f)
            val text = currentFilteredText.ifBlank { fullRawText }
            if (text.isNotEmpty()) copyToClipboard("SwiftSpace Logs", text)
        }
        binding.btnShareLog.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.92f)
            shareCurrentLogs()
        }

        switchTab(Tab.FINDINGS)
        loadLogs()
    }

    private fun buildAppFilterChips(initialPkg: String?, initialLabel: String?) {
        val list = mutableListOf<AppFilter>()
        list += AppFilter(FILTER_ALL, getString(R.string.log_filter_all), emptyList())
        list += AppFilter(FILTER_HOST, getString(R.string.log_filter_host), listOf(packageName, "SwiftSpace", "BlackBox", "Bcore"))
        list += AppFilter(GmsCore.GMS_PKG, "GMS", listOf(GmsCore.GMS_PKG, GmsCore.GSF_PKG, "GooglePlayServices"))
        list += AppFilter(GmsCore.VENDING_PKG, "Play Store", listOf(GmsCore.VENDING_PKG, "Finsky"))

        val seen = mutableSetOf(FILTER_ALL, FILTER_HOST, GmsCore.GMS_PKG, GmsCore.VENDING_PKG)
        val pm = packageManager
        for (group in runCatching { CloneStore.groups() }.getOrDefault(emptyList())) {
            for (clone in runCatching { CloneStore.groupClones(group.id) }.getOrDefault(emptyList())) {
                if (clone.packageName in seen || CloneStore.isHelper(clone.packageName)) continue
                seen += clone.packageName
                val appLabel = clone.label?.takeIf { it.isNotBlank() }
                    ?: runCatching { pm.getApplicationLabel(pm.getApplicationInfo(clone.packageName, 0)).toString() }.getOrNull()
                    ?: clone.packageName.substringAfterLast('.')
                val shortTag = clone.packageName.substringAfterLast('.')
                list += AppFilter(
                    clone.packageName,
                    appLabel,
                    listOf(clone.packageName, appLabel, shortTag).filter { it.length >= 3 }.distinct()
                )
            }
        }
        if (initialPkg != null && initialPkg !in seen) {
            list += AppFilter(
                initialPkg,
                initialLabel ?: initialPkg.substringAfterLast('.'),
                listOfNotNull(initialPkg, initialLabel).distinct()
            )
        }
        appFilters = list
        selectedFilterId = initialPkg ?: FILTER_ALL

        binding.appFilterChips.removeAllViews()
        for (filter in list) {
            val chip = Chip(this).apply {
                text = filter.label
                isCheckable = true
                isChecked = filter.id == selectedFilterId
                chipCornerRadius = dp(18).toFloat()
                setOnCheckedChangeListener { _, checked ->
                    if (checked) {
                        selectedFilterId = filter.id
                        applyFilters()
                    }
                }
            }
            binding.appFilterChips.addView(chip)
        }
    }

    private fun switchTab(tab: Tab) {
        currentTab = tab
        val activeBg = R.drawable.bg_m3e_pill_status
        val activeTint = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.primary_container))
        val activeText = ContextCompat.getColor(this, R.color.on_primary_container)
        val idleText = ContextCompat.getColor(this, R.color.secondary_text)

        fun style(view: TextView, selected: Boolean) {
            if (selected) {
                view.setBackgroundResource(activeBg)
                view.backgroundTintList = activeTint
                view.setTextColor(activeText)
            } else {
                view.background = null
                view.backgroundTintList = null
                view.setTextColor(idleText)
            }
        }
        style(binding.tabFindings, tab == Tab.FINDINGS)
        style(binding.tabEntries, tab == Tab.ENTRIES)
        style(binding.tabRaw, tab == Tab.RAW)

        binding.findingsScroll.visibility = if (tab == Tab.FINDINGS) View.VISIBLE else View.GONE
        binding.logsRecycler.visibility = if (tab == Tab.ENTRIES) View.VISIBLE else View.GONE
        binding.rawCard.visibility = if (tab == Tab.RAW) View.VISIBLE else View.GONE
    }

    private fun updateErrorsOnlyButton() {
        val bg = if (errorsOnly) R.color.error_container else R.color.surface_container_high
        val fg = if (errorsOnly) R.color.on_error_container else R.color.secondary_text
        binding.btnErrorsOnly.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, bg))
        binding.btnErrorsOnly.setTextColor(ContextCompat.getColor(this, fg))
    }

    private fun loadLogs() {
        binding.statusStrip.text = getString(R.string.self_check_running)
        thread {
            val sb = StringBuilder()
            val crashText = GuestCrashJournal.exportText(this, redact = true)
            if (crashText.isNotBlank()) {
                sb.appendLine("=== PERSISTENT CRASH JOURNAL ===")
                sb.appendLine(crashText)
            }
            val engineFiles = runCatching {
                FileLog.getLogDir(this).listFiles()
                    ?.sortedByDescending { it.lastModified() }
                    .orEmpty()
            }.getOrDefault(emptyList())
            for (file in engineFiles.take(3)) {
                sb.appendLine("=== ENGINE LOG: ${file.name} ===")
                runCatching {
                    val content = file.readText()
                    sb.appendLine(if (content.length > 60_000) content.takeLast(60_000) else content)
                }
            }
            runCatching {
                sb.appendLine("=== RECENT LOGCAT ===")
                val process = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "600", "-v", "threadtime"))
                val out = process.inputStream.bufferedReader().use { it.readText() }
                sb.appendLine(out)
            }
            val raw = sb.toString()
            val parsed = parseEntries(raw)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                fullRawText = raw
                allEntries = parsed
                applyFilters()
            }
        }
    }

    private fun parseEntries(raw: String): List<LogEntry> {
        val result = ArrayList<LogEntry>(256)
        for (line in raw.lineSequence()) {
            val trimmed = line.trimEnd()
            if (trimmed.isBlank()) continue
            val m = THREADTIME_RE.find(trimmed)
            if (m != null) {
                result += LogEntry(
                    time = m.groupValues[1],
                    pid = m.groupValues[2],
                    level = m.groupValues[3],
                    tag = m.groupValues[4].trim(),
                    message = m.groupValues[5],
                    raw = trimmed
                )
            } else {
                val lvl = when {
                    trimmed.contains("FATAL", true) || trimmed.contains("Exception") || trimmed.contains("Error") -> "E"
                    trimmed.contains("WARN", true) || trimmed.startsWith("W/") -> "W"
                    trimmed.startsWith("===") -> "I"
                    else -> "D"
                }
                result += LogEntry("", "", lvl, "Engine", trimmed, trimmed)
            }
        }
        return result
    }

    private fun applyFilters() {
        val activeApp = appFilters.firstOrNull { it.id == selectedFilterId }
        val query = binding.filterInput.text?.toString()?.trim().orEmpty()

        val matchedPids = HashSet<String>()
        if (activeApp != null && activeApp.matchTerms.isNotEmpty()) {
            for (entry in allEntries) {
                if (entry.pid.isNotEmpty() && activeApp.matchTerms.any { term ->
                        entry.raw.contains(term, ignoreCase = true)
                    }
                ) {
                    matchedPids += entry.pid
                }
            }
        }

        val filtered = allEntries.filter { entry ->
            val appMatch = if (activeApp == null || activeApp.matchTerms.isEmpty()) true
            else (entry.pid.isNotEmpty() && entry.pid in matchedPids) ||
                activeApp.matchTerms.any { entry.raw.contains(it, ignoreCase = true) }

            val levelMatch = !errorsOnly || entry.level == "E" || entry.level == "F" || entry.level == "W"
            val queryMatch = query.isEmpty() || entry.raw.contains(query, ignoreCase = true)
            appMatch && levelMatch && queryMatch
        }

        val rawFiltered = filtered.joinToString("\n") { it.raw }
        currentFilteredText = rawFiltered

        val errorCount = filtered.count { it.level == "E" || it.level == "F" }
        val warnCount = filtered.count { it.level == "W" }
        val label = activeApp?.label ?: getString(R.string.log_filter_all)
        binding.statusStrip.text = getString(R.string.log_status_format, label, filtered.size, errorCount, warnCount)

        renderFindings(LogAnalyzer.analyze(rawFiltered))
        entryAdapter.submit(filtered.asReversed())
        binding.logContent.text = rawFiltered.ifBlank {
            if (fullRawText.isBlank()) getString(R.string.log_empty) else getString(R.string.log_filter_no_match)
        }
    }

    private fun renderFindings(findings: List<LogAnalyzer.Finding>) {
        val container = binding.findingsContainer
        container.removeAllViews()
        if (findings.isEmpty()) {
            val emptyCard = TextView(this).apply {
                text = getString(R.string.log_no_findings_card)
                setTextColor(ContextCompat.getColor(this@LogActivity, R.color.on_tertiary_container))
                setBackgroundResource(R.drawable.bg_m3e_group_single)
                backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this@LogActivity, R.color.tertiary_container))
                setPadding(dp(18), dp(22), dp(18), dp(22))
                textSize = 14f
                gravity = android.view.Gravity.CENTER
            }
            val lp = android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(14)
                marginEnd = dp(14)
                topMargin = dp(8)
            }
            container.addView(emptyCard, lp)
            return
        }

        val inflater = LayoutInflater.from(this)
        for (f in findings) {
            val card = ItemLogFindingBinding.inflate(inflater, container, false)
            val (bgRes, fgRes) = when (f.category) {
                LogAnalyzer.Category.FATAL_CRASH,
                LogAnalyzer.Category.NATIVE_CRASH,
                LogAnalyzer.Category.ANR -> R.color.error_container to R.color.on_error_container
                LogAnalyzer.Category.SECURITY_DENIED,
                LogAnalyzer.Category.PROVIDER_DENIED,
                LogAnalyzer.Category.BIND_FAILURE -> R.color.secondary_container to R.color.on_secondary_container
                else -> R.color.primary_container to R.color.on_primary_container
            }
            card.findingBadge.text = f.category.displayLabel
            card.findingBadge.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, bgRes))
            card.findingBadge.setTextColor(ContextCompat.getColor(this, fgRes))
            card.findingCount.text = "x${f.count}"
            card.findingTitle.text = f.signature
            card.findingExplanation.text = f.explanation
            card.findingSample.text = f.sample
            card.root.setOnClickListener {
                copyToClipboard("SwiftSpace Finding", "[${f.category.displayLabel}] x${f.count} ${f.signature}\n${f.sample}")
            }
            container.addView(card.root)
        }
    }

    private fun shareCurrentLogs() {
        val text = currentFilteredText.ifBlank { fullRawText }
        if (text.isBlank()) {
            toast(R.string.log_empty)
            return
        }
        runCatching {
            val dir = File(cacheDir, "shared_logs").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(dir, "swiftspace_${selectedFilterId.replace(Regex("[^a-zA-Z0-9_]"), "_")}_$stamp.txt")
            outFile.writeText(GuestCrashRedactor.redact(text), Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", outFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "SwiftSpace App Logs")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, getString(R.string.share_logs_chooser_title)))
        }.onFailure {
            toast(R.string.share_logs_failed)
        }
    }

    private fun copyToClipboard(label: String, text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        toast(R.string.self_check_copied)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private class LogEntryAdapter(
        private val onClick: (LogEntry) -> Unit
    ) : RecyclerView.Adapter<LogEntryAdapter.VH>() {

        private var items: List<LogEntry> = emptyList()

        fun submit(next: List<LogEntry>) {
            items = next
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val binding = ItemLogEntryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return VH(binding)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            val b = holder.binding
            val ctx = b.root.context

            b.logLevel.text = item.level
            val (bg, fg) = when (item.level) {
                "E", "F" -> R.color.error_container to R.color.on_error_container
                "W" -> R.color.secondary_container to R.color.on_secondary_container
                "I" -> R.color.tertiary_container to R.color.on_tertiary_container
                else -> R.color.surface_container_high to R.color.secondary_text
            }
            b.logLevel.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, bg))
            b.logLevel.setTextColor(ContextCompat.getColor(ctx, fg))

            b.logTag.text = if (item.pid.isNotEmpty()) "${item.tag} (${item.pid})" else item.tag
            b.logTime.text = item.time
            b.logMessage.text = item.message
            b.root.setOnClickListener { onClick(item) }
        }

        override fun getItemCount(): Int = items.size

        class VH(val binding: ItemLogEntryBinding) : RecyclerView.ViewHolder(binding.root)
    }

    companion object {
        private const val FILTER_ALL = "__all__"
        private const val FILTER_HOST = "__host__"
        private const val EXTRA_PACKAGE = "extra_log_package"
        private const val EXTRA_LABEL = "extra_log_label"

        private val THREADTIME_RE = Regex(
            """^\d{2}-\d{2}\s+(\d{2}:\d{2}:\d{2}\.\d{3})\s+(\d+)\s+\d+\s+([VDIWEFA])\s+([^:]+):\s*(.*)$"""
        )

        fun start(context: Context) {
            context.startActivity(Intent(context, LogActivity::class.java))
        }

        fun startForApp(context: Context, packageName: String, appLabel: String) {
            context.startActivity(
                Intent(context, LogActivity::class.java)
                    .putExtra(EXTRA_PACKAGE, packageName)
                    .putExtra(EXTRA_LABEL, appLabel)
            )
        }
    }
}
