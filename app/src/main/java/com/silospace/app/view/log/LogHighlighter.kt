package com.silospace.app.view.log

import android.graphics.Color
import android.graphics.Typeface
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan

/**
 * Smart highlighting for the log detail viewer.
 *
 * Level coloring (E/F red, W orange, I dark, D/V muted gray) with a
 * level pill, muted timestamp/tag, and key highlighting for exception
 * class names, "Caused by:", stack frames, FATAL EXCEPTION / ANR /
 * crash headers, and the clone's own package name. Search matches get
 * a yellow background on top without clobbering level colors.
 *
 * Built for the capped display window (<=1000 lines); call off the UI
 * thread.
 */
object LogHighlighter {

    data class Palette(
        val primary: Int,
        val muted: Int,
        val indigo: Int,
        val error: Int,
        val warn: Int,
        val errorBg: Int,
        val warnBg: Int,
        val infoBg: Int,
        val debugBg: Int,
        val searchBg: Int,
        val currentErrorBg: Int,
        val white: Int
    )

    // MM-DD HH:MM:SS.mmm  pid  tid L Tag: message
    private val THREADTIME = Regex(
        """^(\d\d-\d\d \d\d:\d\d:\d\d\.\d+)\s+(\d+)\s+(\d+)\s+([VDIWEF])\s+([^:]{0,80}):\s?(.*)$"""
    )
    // Exception/Error class names, optionally fully qualified. Bare
    // "Exception"/"Error" words are filtered out in code to avoid
    // highlighting ordinary prose like "Error loading file".
    private val EXCEPTION = Regex(
        """\b(?:[a-zA-Z_][\w$]*\.)*[A-Z][\w$]*?(?:Exception|Error)\b"""
    )
    private val STACK_FRAME = Regex("""^(\s*at\s+)([\w$.]+)(\([^)]*\))""")
    private val FATAL = Regex("""FATAL EXCEPTION""")
    private val ANR = Regex("""\bANR\b""")

    /** Line indexes (within [lines]) that count as error locations. */
    fun errorLineIndexes(lines: List<String>): List<Int> {
        val result = ArrayList<Int>()
        for ((index, line) in lines.withIndex()) {
            if (isErrorLocation(line)) result.add(index)
        }
        return result
    }

    fun isErrorLocation(line: String): Boolean {
        if (line.startsWith("==== CRASH")) return true
        val match = THREADTIME.matchEntire(line)
        if (match != null) {
            val level = match.groupValues[4]
            if (level == "E" || level == "F") return true
            val message = match.groupValues[6]
            return FATAL.containsMatchIn(message) || ANR.containsMatchIn(message)
        }
        return line.contains("Caused by:") || FATAL.containsMatchIn(line)
    }

    fun build(
        lines: List<String>,
        packageName: String,
        query: String,
        currentErrorLine: Int,
        palette: Palette
    ): SpannableStringBuilder {
        val builder = SpannableStringBuilder()
        for ((index, line) in lines.withIndex()) {
            val lineStart = builder.length
            builder.append(line)
            if (index < lines.lastIndex) builder.append('\n')
            highlightLine(builder, lineStart, line, packageName, palette)
            if (index == currentErrorLine) {
                span(
                    builder, BackgroundColorSpan(palette.currentErrorBg),
                    lineStart, lineStart + line.length, priority = 1
                )
            }
        }
        if (query.isNotEmpty()) {
            highlightSearch(builder, query, palette)
        }
        return builder
    }

    private fun highlightLine(
        builder: SpannableStringBuilder,
        start: Int,
        line: String,
        packageName: String,
        palette: Palette
    ) {
        val end = start + line.length
        when {
            line.startsWith("==== CRASH") -> {
                span(builder, BackgroundColorSpan(palette.error), start, end)
                span(builder, ForegroundColorSpan(palette.white), start, end)
                span(builder, StyleSpan(Typeface.BOLD), start, end)
                return
            }
            line.startsWith("# ") -> {
                span(builder, ForegroundColorSpan(palette.muted), start, end)
                return
            }
            line.startsWith("---- ") -> {
                span(builder, BackgroundColorSpan(palette.infoBg), start, end)
                span(builder, ForegroundColorSpan(palette.indigo), start, end)
                span(builder, StyleSpan(Typeface.BOLD), start, end)
                return
            }
        }

        val match = THREADTIME.matchEntire(line)
        if (match != null) {
            val level = match.groupValues[4]
            val levelColor = when (level) {
                "E", "F" -> palette.error
                "W" -> palette.warn
                "I" -> palette.primary
                else -> palette.muted
            }
            val levelBg = when (level) {
                "E", "F" -> palette.errorBg
                "W" -> palette.warnBg
                "I" -> palette.infoBg
                else -> palette.debugBg
            }
            // Timestamp + pid/tid muted.
            val timeRange = match.groups[1]!!.range
            val tidRange = match.groups[3]!!.range
            span(
                builder, ForegroundColorSpan(palette.muted),
                start + timeRange.first, start + tidRange.last + 1
            )
            // Level pill.
            val levelRange = match.groups[4]!!.range
            span(
                builder, BackgroundColorSpan(levelBg),
                start + levelRange.first, start + levelRange.last + 1
            )
            span(
                builder, ForegroundColorSpan(levelColor),
                start + levelRange.first, start + levelRange.last + 1
            )
            span(
                builder, StyleSpan(Typeface.BOLD),
                start + levelRange.first, start + levelRange.last + 1
            )
            // Tag indigo-muted.
            val tagRange = match.groups[5]!!.range
            if (!tagRange.isEmpty()) {
                span(
                    builder, ForegroundColorSpan(palette.indigo),
                    start + tagRange.first, start + tagRange.last + 1
                )
            }
            // Message colored by level.
            val msgRange = match.groups[6]!!.range
            if (!msgRange.isEmpty()) {
                span(
                    builder, ForegroundColorSpan(levelColor),
                    start + msgRange.first, start + msgRange.last + 1
                )
                highlightKeys(
                    builder, start + msgRange.first, match.groupValues[6],
                    packageName, palette
                )
            }
            return
        }

        // Non-threadtime lines: crash stack traces and markers.
        val frame = STACK_FRAME.find(line)
        if (frame != null) {
            span(builder, ForegroundColorSpan(palette.muted), start, end)
            val classRange = frame.groups[2]!!.range
            span(
                builder, ForegroundColorSpan(palette.indigo),
                start + classRange.first, start + classRange.last + 1
            )
            span(
                builder, StyleSpan(Typeface.BOLD),
                start + classRange.first, start + classRange.last + 1
            )
            highlightKeys(builder, start, line, packageName, palette)
            return
        }
        if (line.contains("Caused by:")) {
            span(builder, ForegroundColorSpan(palette.error), start, end)
            span(builder, StyleSpan(Typeface.BOLD), start, end)
        }
        highlightKeys(builder, start, line, packageName, palette)
    }

    /** Exception names, FATAL/ANR, and the clone's own package. */
    private fun highlightKeys(
        builder: SpannableStringBuilder,
        start: Int,
        text: String,
        packageName: String,
        palette: Palette
    ) {
        for (match in EXCEPTION.findAll(text)) {
            val name = match.value
            if (name == "Exception" || name == "Error") continue
            span(
                builder, BackgroundColorSpan(palette.errorBg),
                start + match.range.first, start + match.range.last + 1
            )
            span(
                builder, ForegroundColorSpan(palette.error),
                start + match.range.first, start + match.range.last + 1
            )
            span(
                builder, StyleSpan(Typeface.BOLD),
                start + match.range.first, start + match.range.last + 1
            )
        }
        for (regex in listOf(FATAL, ANR)) {
            for (match in regex.findAll(text)) {
                span(
                    builder, BackgroundColorSpan(palette.error),
                    start + match.range.first, start + match.range.last + 1
                )
                span(
                    builder, ForegroundColorSpan(palette.white),
                    start + match.range.first, start + match.range.last + 1
                )
                span(
                    builder, StyleSpan(Typeface.BOLD),
                    start + match.range.first, start + match.range.last + 1
                )
            }
        }
        if (packageName.isNotEmpty()) {
            var index = text.indexOf(packageName)
            while (index >= 0) {
                span(
                    builder, ForegroundColorSpan(palette.indigo),
                    start + index, start + index + packageName.length
                )
                span(
                    builder, StyleSpan(Typeface.BOLD),
                    start + index, start + index + packageName.length
                )
                index = text.indexOf(packageName, index + packageName.length)
            }
        }
    }

    private fun highlightSearch(
        builder: SpannableStringBuilder,
        query: String,
        palette: Palette
    ) {
        val text = builder.toString()
        var index = text.indexOf(query, ignoreCase = true)
        while (index >= 0) {
            // Highest priority so the yellow search background wins over
            // level/key backgrounds without removing their text colors.
            span(
                builder, BackgroundColorSpan(palette.searchBg),
                index, index + query.length, priority = 10
            )
            index = text.indexOf(query, index + query.length, ignoreCase = true)
        }
    }

    private fun span(
        builder: SpannableStringBuilder,
        what: Any,
        start: Int,
        end: Int,
        priority: Int = 0
    ) {
        if (start >= end || start < 0 || end > builder.length) return
        val flags = Spannable.SPAN_EXCLUSIVE_EXCLUSIVE or
            (priority shl Spannable.SPAN_PRIORITY_SHIFT)
        builder.setSpan(what, start, end, flags)
    }

    fun paletteFromColors(
        primary: Int, muted: Int, indigo: Int, error: Int, warn: Int, white: Int
    ): Palette = Palette(
        primary = primary,
        muted = muted,
        indigo = indigo,
        error = error,
        warn = warn,
        errorBg = Color.rgb(249, 227, 224),
        warnBg = Color.rgb(251, 238, 219),
        infoBg = Color.rgb(227, 231, 247),
        debugBg = Color.rgb(238, 240, 244),
        searchBg = Color.rgb(255, 229, 138),
        currentErrorBg = Color.rgb(252, 213, 208),
        white = white
    )
}
