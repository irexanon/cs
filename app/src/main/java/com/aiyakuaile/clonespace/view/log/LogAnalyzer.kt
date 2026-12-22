package com.aiyakuaile.clonespace.view.log

/**
 * Automatic root-cause classification of a clone log session.
 *
 * Groups the noisy lines (FATAL blocks, self-finish, permission
 * denials, bind/provider failures) into a short deduplicated summary
 * so one glance at the top of the log page — or one self-check
 * report — shows what actually went wrong, instead of scrolling
 * thousands of lines. Known signatures get a stable category; the
 * sample line keeps the concrete exception for the developer.
 */
object LogAnalyzer {

    enum class Category {
        FATAL_CRASH,
        SELF_FINISH,
        SECURITY_DENIED,
        BIND_FAILURE,
        PROVIDER_DENIED,
        NATIVE_CRASH,
        ANR,
        OTHER_ERROR
    }

    data class Finding(
        val category: Category,
        val signature: String,
        val count: Int,
        val sample: String
    )

    private val EXCEPTION_RE = Regex(
        """((?:java|android|kotlin|com\.google|org\.chromium)[\w.$]*(?:Exception|Error|Throwable))(?::\s*(.*))?"""
    )

    /** Classify [text]; findings sorted by severity then count. */
    fun analyze(text: String): List<Finding> {
        if (text.isBlank()) return emptyList()
        val counts = LinkedHashMap<Pair<Category, String>, Int>()
        val samples = HashMap<Pair<Category, String>, String>()

        fun add(category: Category, signature: String, sample: String) {
            val key = category to signature
            counts[key] = (counts[key] ?: 0) + 1
            if (!samples.containsKey(key)) samples[key] = sample.trim().take(220)
        }

        var inFatalBlock = false
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            when {
                line.contains("FATAL EXCEPTION") || line.startsWith("==== CRASH") -> {
                    inFatalBlock = true
                }
                line.contains("finishAffinity called") -> {
                    add(Category.SELF_FINISH, "finishAffinity", line)
                }
                line.contains("Fatal signal") || line.contains("tombstone") ||
                    line.contains("SIGSEGV") || line.contains("SIGABRT") -> {
                    add(Category.NATIVE_CRASH, "native signal", line)
                }
                line.contains("ANR in ") || line.contains("Input dispatching timed out") -> {
                    add(Category.ANR, "anr", line)
                }
                line.contains("primitive-return guard:") -> {
                    // Breadcrumb naming the proxy path that returned
                    // null/wrong-boxed for a primitive method; keep
                    // the method identity in the signature.
                    add(
                        Category.OTHER_ERROR,
                        "primitive-return guard: " +
                            line.substringAfter("primitive-return guard:")
                                .trim().take(110),
                        line
                    )
                }
            }

            val match = EXCEPTION_RE.find(line) ?: continue
            val exception = match.groupValues[1].substringAfterLast('.')
            val message = match.groupValues.getOrNull(2)?.trim().orEmpty()
            val signature = knownSignature(exception, message)
            val category = when {
                inFatalBlock -> Category.FATAL_CRASH
                exception == "SecurityException" &&
                    (message.contains("provider", true) ||
                        message.contains("INTERNAL_BROADCAST") ||
                        message.contains("Calling uid")) -> Category.PROVIDER_DENIED
                exception == "SecurityException" -> Category.SECURITY_DENIED
                // Not bare "bind": the chimera path
                // files/binder_buffer_size.txt contains it and was
                // misreported as BIND_FAILURE x12 (v0.8.24 GMS).
                message.contains("not allowed to bind", true) ||
                    message.contains("unable to bind", true) ||
                    message.contains("bindService", true) ||
                    exception == "IllegalArgumentException" &&
                    message.contains("cannot schedule job") -> Category.BIND_FAILURE
                else -> Category.OTHER_ERROR
            }
            // Stack frames repeat the same exception; only count lines
            // that carry the exception header, not "at ..." frames.
            if (line.startsWith("at ") || line.contains(" at ") && line.contains("(") ||
                exception == "createException" || exception == "readException" ||
                line.startsWith("Caused by:") && inFatalBlock.not()
            ) {
                continue
            }
            add(category, signature, line)
            if (inFatalBlock && exception.isNotEmpty()) {
                // One FATAL block = one finding; following frames are noise.
                inFatalBlock = false
            }
        }

        return counts.entries
            .map { (key, count) ->
                Finding(key.first, key.second, count, samples[key].orEmpty())
            }
            .sortedWith(
                compareBy<Finding> { it.category.ordinal }
                    .thenByDescending { it.count }
            )
            .take(MAX_FINDINGS)
    }

    /**
     * Stable signature for known root causes seen in the field, so the
     * same failure groups together across sessions and versions.
     */
    private fun knownSignature(exception: String, message: String): String {
        val m = message.lowercase()
        return when {
            m.contains("safetycenter") -> "SafetyCenter denied by real service"
            m.contains("application restrictions") ->
                "getApplicationRestrictions denied (system-only)"
            m.contains("interact_across_users") ->
                "broadcast as other user denied"
            m.contains("callerpackagename does not match") ->
                "caller package / uid mismatch"
            m.contains("calling uid") && m.contains("source uid") ->
                "provider attribution uid mismatch"
            m.contains("change_configuration") ->
                "setApplicationLocales permission denied"
            m.contains("cannot schedule job") -> "job scheduled under guest package"
            m.contains("not allowed to bind") -> "bind to unexported service denied"
            m.contains("cn.google") -> "CN GMS feature marker"
            m.contains("binder_buffer_size") ->
                "chimera binder_buffer_size missing (benign, default size used)"
            m.contains("app_chimera") ->
                "chimera module file missing under app_chimera: " +
                    message.substringAfterLast('/')
            m.contains("service without chimera impl") ->
                "Service without Chimera impl (module not staged/loaded)"
            m.contains("expected to unbox") ->
                "proxy returned null for primitive method (unbox NPE)"
            m.contains("primitive-return guard") ->
                "primitive-return guard answered default (see breadcrumb)"
            exception == "ApiException" && m.startsWith("20") ->
                "ApiException 20: GMS connection lost (service disconnected)"
            exception == "InvalidConfigException" ->
                "phenotype InvalidConfigException: " + pathTail(message)
            else -> if (message.isEmpty()) exception
            else "$exception: ${pathTail(message)}"
        }
    }

    /**
     * Signature tail for path-bearing messages. Taking the first 90
     * chars truncated virtual paths before the filename
     * (".../user_de/0/com.google.android.gms/fi"), hiding exactly the
     * part that identifies the failure; keep the last segments.
     */
    private fun pathTail(message: String): String {
        if (message.length <= 90) return message
        val slash = message.lastIndexOf('/', message.length - 60)
        return if (slash > 0) "..." + message.substring(slash)
        else message.takeLast(90)
    }

    /** Plain-text summary for reports (developer-facing, English). */
    fun summarizeText(text: String): String {
        val findings = analyze(text)
        if (findings.isEmpty()) return "no FATAL/error findings"
        return findings.joinToString("\n") { f ->
            "- [${f.category}] x${f.count} ${f.signature}"
        }
    }

    private const val MAX_FINDINGS = 12
}
