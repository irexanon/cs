package com.onebitmonochrome.blacksbbox.view.log

/**
 * Summarizes fatal exceptions, security/provider denials, bind failures, and native crashes
 * from FileLog / logcat output with plain-English explanations.
 */
object LogAnalyzer {

    enum class Category(val displayLabel: String) {
        FATAL_CRASH("FATAL"),
        NATIVE_CRASH("NATIVE"),
        ANR("ANR"),
        SECURITY_DENIED("SECURITY"),
        PROVIDER_DENIED("PROVIDER"),
        BIND_FAILURE("BIND"),
        SELF_FINISH("FINISH"),
        OTHER_ERROR("ERROR")
    }

    data class Finding(
        val category: Category,
        val signature: String,
        val explanation: String,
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
        val explanations = HashMap<Pair<Category, String>, String>()

        fun add(category: Category, signature: String, explanation: String, sample: String) {
            val key = category to signature
            counts[key] = (counts[key] ?: 0) + 1
            if (!samples.containsKey(key)) {
                samples[key] = sample.trim().take(240)
                explanations[key] = explanation
            }
        }

        var inFatalBlock = false
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            when {
                line.contains("FATAL EXCEPTION") || line.startsWith("==== CRASH") -> inFatalBlock = true
                line.contains("finishAffinity called") ->
                    add(Category.SELF_FINISH, "App called finishAffinity", "The app voluntarily closed its screen.", line)
                line.contains("Fatal signal") || line.contains("tombstone") ||
                    line.contains("SIGSEGV") || line.contains("SIGABRT") ->
                    add(Category.NATIVE_CRASH, "Native crash signal", "A native C/C++ library crashed inside the process.", line)
                line.contains("ANR in ") || line.contains("Input dispatching timed out") ->
                    add(Category.ANR, "App not responding (ANR)", "The main UI thread froze for too long.", line)
                line.contains("Unable to bind to service", true) ->
                    add(Category.BIND_FAILURE, "Unable to bind to service", "A virtualized service connection failed or timed out.", line)
            }

            val match = EXCEPTION_RE.find(line) ?: continue
            val exception = match.groupValues[1].substringAfterLast('.')
            val message = match.groupValues.getOrNull(2)?.trim().orEmpty()
            if (line.startsWith("at ") || (line.contains(" at ") && line.contains("(")) ||
                exception == "createException" || exception == "readException" ||
                (line.startsWith("Caused by:") && !inFatalBlock)
            ) {
                continue
            }

            val (signature, explanation) = knownSignature(exception, message)
            val category = when {
                inFatalBlock -> Category.FATAL_CRASH
                exception == "SecurityException" &&
                    (message.contains("provider", true) ||
                        message.contains("does not belong to", true) ||
                        message.contains("INTERNAL_BROADCAST") ||
                        message.contains("Calling uid", true)) -> Category.PROVIDER_DENIED
                exception == "SecurityException" -> Category.SECURITY_DENIED
                message.contains("not allowed to bind", true) ||
                    message.contains("unable to bind", true) ||
                    message.contains("bindService", true) -> Category.BIND_FAILURE
                else -> Category.OTHER_ERROR
            }
            add(category, signature, explanation, line)
            if (inFatalBlock && exception.isNotEmpty()) {
                inFatalBlock = false
            }
        }

        return counts.entries
            .map { (key, count) ->
                Finding(
                    category = key.first,
                    signature = key.second,
                    explanation = explanations[key].orEmpty(),
                    count = count,
                    sample = samples[key].orEmpty()
                )
            }
            .sortedWith(
                compareBy<Finding> { it.category.ordinal }
                    .thenByDescending { it.count }
            )
            .take(MAX_FINDINGS)
    }

    private fun knownSignature(exception: String, message: String): Pair<String, String> {
        val m = message.lowercase()
        return when {
            m.contains("access_download_manager") || m.contains("network_stack") || m.contains("getnetworkinfoforuid") ->
                "Network status permission denied" to "Android 15 blocked a guest call to getNetworkInfoForUid. Fixed by fallback hook in v1.2.0."
            m.contains("does not belong to") ->
                "Calling package / UID mismatch" to "A guest package name was forwarded to a system service under host UID. Fixed by host attribution rewrite in v1.2.0."
            m.contains("calling uid") && m.contains("source uid") ->
                "Provider AttributionSource UID mismatch" to "ContentProvider AttributionSource UID did not match the calling host UID."
            m.contains("safetycenter") ->
                "SafetyCenter access denied" to "System SafetyCenter denied the request from the sandboxed app."
            m.contains("interact_across_users") ->
                "Cross-user broadcast denied" to "Android blocked a broadcast targeting another user profile."
            m.contains("cannot schedule job") ->
                "Job scheduled under guest package" to "JobScheduler rejected a job using the cloned app package name."
            m.contains("not allowed to bind") || m.contains("unable to bind") ->
                "Service bind denied" to "The system or app could not bind to an unexported or proxy service."
            exception == "ApiException" && m.startsWith("20") ->
                "GMS connection lost (ApiException 20)" to "Google Play Services lost its IPC connection."
            else -> {
                val sig = if (message.isEmpty()) exception else "$exception: ${pathTail(message)}"
                sig to "Check the App Logs tab for the full stack trace around this entry."
            }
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
            "- [${f.category.displayLabel}] x${f.count} ${f.signature}"
        }
    }

    private const val MAX_FINDINGS = 16
}
