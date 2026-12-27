package com.onebitmonochrome.blacksbbox.util

/**
 * Ported from KongyeLocation release notes formatter.
 * Cleans GitHub Markdown release bodies into readable plain-text bullets for M3E cards.
 */
object ReleaseNotesFormatter {
    fun format(raw: String): String {
        if (raw.isBlank()) return ""
        val out = ArrayList<String>()
        for (rawLine in raw.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) {
                if (out.isNotEmpty() && out.last().isNotEmpty()) out += ""
                continue
            }
            val cleaned = when {
                line.startsWith("### ") -> line.removePrefix("### ").trim()
                line.startsWith("## ") -> line.removePrefix("## ").trim()
                line.startsWith("# ") -> line.removePrefix("# ").trim()
                line.startsWith("- ") || line.startsWith("* ") -> "• " + line.substring(2).trim()
                else -> line
            }
            out += stripInlineMarkdown(cleaned)
        }
        while (out.isNotEmpty() && out.last().isEmpty()) out.removeAt(out.lastIndex)
        return out.joinToString("\n")
    }

    private fun stripInlineMarkdown(input: String): String {
        return input
            .replace(Regex("\\[([^\\]]+)\\]\\([^)]+\\)"), "$1")
            .replace("**", "")
            .replace("__", "")
            .replace("`", "")
            .trimEnd()
    }
}
