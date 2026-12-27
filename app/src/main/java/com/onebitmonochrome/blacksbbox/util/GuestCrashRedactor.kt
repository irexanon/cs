package com.onebitmonochrome.blacksbbox.util

/**
 * Ported from AppTwin's GuestCrashRedactor.
 * Scrubs tokens, emails, auth headers, keys, and sensitive user identifiers
 * before crash reports or exported logs leave the device.
 */
object GuestCrashRedactor {

    private val EMAIL_RE = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val BEARER_RE = Regex("""(?i)\b(bearer|basic)\s+[A-Za-z0-9._~+/=-]{8,}""")
    private val SECRET_KV_RE = Regex(
        """(?i)\b(token|access_token|refresh_token|auth|authorization|cookie|set-cookie|password|passwd|secret|api_key|apikey|session_id|android_id)\s*[:=]\s*[^\s,;'"}\]]+"""
    )
    private val JWT_RE = Regex("""\beyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\b""")
    private val HEX_LONG_RE = Regex("""\b[a-fA-F0-9]{32,}\b""")
    private val USER_PATH_RE = Regex("""/(?:storage/emulated/\d+|data/user/\d+)/""")

    fun redact(input: String): String {
        if (input.isEmpty()) return input
        var out = input
        out = JWT_RE.replace(out, "[REDACTED_JWT]")
        out = BEARER_RE.replace(out) { "${it.groupValues[1]} [REDACTED_TOKEN]" }
        out = SECRET_KV_RE.replace(out) { "${it.groupValues[1]}=[REDACTED]" }
        out = EMAIL_RE.replace(out, "[REDACTED_EMAIL]")
        out = HEX_LONG_RE.replace(out, "[REDACTED_ID]")
        out = USER_PATH_RE.replace(out, "/[USER_PATH]/")
        return out
    }
}
