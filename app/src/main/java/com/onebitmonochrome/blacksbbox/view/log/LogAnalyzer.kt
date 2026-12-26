package com.onebitmonochrome.blacksbbox.view.log

/**
 * Summarizes fatal exceptions, security/provider denials, bind failures, and native crashes
 * from Mikan FileLog / logcat output (ported from SiloSpace).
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
                message.contains("not allowed to bind", true) ||
                    message.contains("unable to bind", true) ||
                    message.contains("bindService", true) -> Category.BIND_FAILURE
                else -> Category.OTHER_ERROR
            }

            if (line.startsWith("at ") || (line.contains(" at ") && line.contains("(")) ||
                exception == "createException" || exception == "readException" ||
                (line.startsWith("Caused by:") && !inFatalBlock)
            ) {
                continue
            }

            add(category, signature, line)
            if (inFatalBlock && exception.isNotEmpty()) {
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

    private fun knownSignature(exception: String, message: String): String {
        val m = message.lowercase()
        return when {
            m.contains("safetycenter") -> "SafetyCenter denied by real service"
            m.contains("interact_across_users") -> "broadcast as other user denied"
            m.contains("callerpackagename does not match") -> "caller package / uid mismatch"
            m.contains("calling uid") && m.contains("source uid") -> "provider attribution uid mismatch"
            m.contains("cannot schedule job") -> "job scheduled under guest package"
            m.contains("not allowed to bind") -> "bind to unexported service denied"
            exception == "ApiException" && m.startsWith("20") -> "ApiException 20: GMS connection lost"
            else -> if (message.isEmpty()) exception else "$exception: ${pathTail(message)}"
        }
    }

    private fun pathTail(message: String): String {
        if (message.length <= 90) return message
        val slash = message.lastIndexOf('/', message.length - 60)
        return if (slash > 0) "..." + message.substring(slash) else message.takeLast(90)
    }

    fun summarizeText(text: String): String {
        val findings = analyze(text)
        if (findings.isEmpty()) return "No FATAL or error findings detected."
        return findings.joinToString("\n") { f ->
            "- [${f.category}] x${f.count} ${f.signature}"
        }
    }

    private const val MAX_FINDINGS = 12
}
