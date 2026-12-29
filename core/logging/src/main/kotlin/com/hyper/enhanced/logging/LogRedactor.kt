package com.hyper.enhanced.logging

import java.security.MessageDigest

/**
 * Redacts sensitive tokens, cookies, authorization headers, access keys, session/UID values,
 * `.ics` subscription URL query strings, academic portal query strings, user-identifying
 * path segments, and oversized payloads/stack traces before logs are buffered or exported.
 */
object LogRedactor {
    private const val REDACTED = "<REDACTED>"

    const val DEFAULT_MAX_PAYLOAD_CHARS = 2048
    const val DEFAULT_MAX_THROWABLE_CHARS = 1024
    const val DEFAULT_MAX_STACKTRACE_LINES = 12
    const val DEFAULT_MAX_STACKTRACE_CHARS = 1500
    private const val UID_HASH_HEX_LEN = 8

    private val AUTH_SCHEME_REGEX = Regex(
        """(?i)\b(Bearer|Basic)\s+[A-Za-z0-9._~+/=-]{6,}"""
    )

    private val HEADER_REGEX = Regex(
        """(?i)\b(authorization|proxy-authorization|cookie|set-cookie|x-auth-token|x-access-token|x-session-token|x-csrf-token|x-api-key|x-access-key)\s*[:=]\s*([^\r\n"]+)"""
    )

    private val JSON_SECRET_REGEX = Regex(
        """(?i)"(token|access_token|accessToken|refresh_token|refreshToken|id_token|idToken|access_key|accessKey|secret_key|secretKey|csrf_token|csrfToken|auth_token|authToken|cookie|cookies|authorization|session|sessionid|session_id|sessionId|session_token|sessionToken|session_key|sessionKey|jsessionid|phpsessid|serviceToken|passToken|ssecurity|password|passwd|pwd|secret|client_secret|clientSecret|api_key|apiKey|private_key|privateKey|ticket|credential|credentials|j_password|verifyCode|captcha)"\s*:\s*"([^"]*)""""
    )

    private val KV_SECRET_REGEX = Regex(
        """(?i)([?&;,\s{(\[]|^)(token|access_token|accessToken|refresh_token|refreshToken|id_token|idToken|access_key|accessKey|secret_key|secretKey|csrf_token|csrfToken|auth_token|authToken|cookie|cookies|session|sessionid|session_id|sessionId|session_token|sessionToken|session_key|sessionKey|jsessionid|phpsessid|sid|serviceToken|passToken|ssecurity|password|passwd|pwd|secret|client_secret|clientSecret|api_key|apiKey|private_key|privateKey|ticket|sign|signature|credential|credentials|j_username|j_password|verifyCode|captcha)=([^&\s;,"'}\])]+)"""
    )

    private val JSON_UID_REGEX = Regex(
        """(?i)"(uid|user_id|userId|open_id|openId|union_id|unionId|account_id|accountId|student_id|studentId|student_no|studentNo|stu_id|stuId|xh|zjh|card_no|cardNo)"\s*:\s*("?)([^",\s}]+)\2"""
    )

    private val KV_UID_REGEX = Regex(
        """(?i)([?&;,\s{(\[]|^)(uid|user_id|userId|open_id|openId|union_id|unionId|account_id|accountId|student_id|studentId|student_no|studentNo|stu_id|stuId|xh|zjh|card_no|cardNo)=([^&\s;,"'}\])]+)"""
    )

    private val ICS_URL_QUERY_REGEX = Regex(
        """(?i)\b((?:https?|webcal)://[^\s"'<>?#]+\.ics)\?[^\s"'<>#]+"""
    )

    private val ACADEMIC_URL_QUERY_REGEX = Regex(
        """(?i)\b(https?://[^\s"'<>?#]*(?:jwgl|jwxt|jiaowu|edusys|xskbcx|kbcx|kbxx|timetable|authserver|cas/login|sso/login|oauth/authorize)[^\s"'<>?#]*)\?[^\s"'<>#]+"""
    )

    private val ACADEMIC_EXTRA_KV_REGEX = Regex(
        """(?i)([?&;,\s{(\[]|^)(xnm|xqm|gnmkdm|xm)=([^&\s;,"'}\])]+)"""
    )

    private val ANDROID_SCOPED_UID_PATH_REGEX = Regex(
        """(/(?:data/user|data/user_de|data/misc_ce|data/misc_de|data/system_ce|data/system_de|data/media|mnt/user|storage/emulated)/)(\d+)(/)"""
    )
    private val ANDROID_VOLUME_UUID_REGEX = Regex("""(/storage/)([0-9A-Fa-f]{4}-[0-9A-Fa-f]{4})(/)""")
    private val HOST_USER_HOME_WIN_REGEX = Regex("""(?i)([A-Z]:\\Users\\)([^\\/\s"']+)""")
    private val HOST_USER_HOME_UNIX_REGEX = Regex("""(/(?:home|Users)/)([^/\s"']+)""")

    private val EMAIL_REGEX = Regex("""(?i)\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}\b""")
    private val CN_PHONE_REGEX = Regex("""(?<![\dA-Za-z_])1[3-9]\d{9}(?![\dA-Za-z_])""")

    /**
     * Full-text redaction without truncating the overall string length.
     * Safe to invoke on complete diagnostics reports.
     */
    fun redact(input: String): String {
        if (input.isEmpty()) return input
        var result = input

        // 1. URL query strings (.ics subscriptions and academic portals)
        result = ICS_URL_QUERY_REGEX.replace(result) { match ->
            "${match.groupValues[1]}?$REDACTED"
        }
        result = ACADEMIC_URL_QUERY_REGEX.replace(result) { match ->
            "${match.groupValues[1]}?$REDACTED"
        }

        // 2. Credentials / tokens / cookies / access keys / sessions
        result = JSON_SECRET_REGEX.replace(result) { match ->
            """"${match.groupValues[1]}":"$REDACTED""""
        }
        result = HEADER_REGEX.replace(result) { match ->
            val value = match.groupValues[2].trim()
            if (value == REDACTED) match.value else "${match.groupValues[1]}: $REDACTED"
        }
        result = AUTH_SCHEME_REGEX.replace(result) { match ->
            "${match.groupValues[1]} $REDACTED"
        }
        result = KV_SECRET_REGEX.replace(result) { match ->
            "${match.groupValues[1]}${match.groupValues[2]}=$REDACTED"
        }

        // 3. UID / account / student ID deterministic hash masking
        result = JSON_UID_REGEX.replace(result) { match ->
            val key = match.groupValues[1]
            val rawValue = match.groupValues[3]
            if (isAlreadyMasked(rawValue)) {
                match.value
            } else {
                """"$key":"${maskHash(rawValue, "UID")}""""
            }
        }
        result = KV_UID_REGEX.replace(result) { match ->
            val prefix = match.groupValues[1]
            val key = match.groupValues[2]
            val rawValue = match.groupValues[3]
            if (isAlreadyMasked(rawValue)) {
                match.value
            } else {
                "$prefix$key=${maskHash(rawValue, "UID")}"
            }
        }
        result = ACADEMIC_EXTRA_KV_REGEX.replace(result) { match ->
            "${match.groupValues[1]}${match.groupValues[2]}=$REDACTED"
        }

        // 4. Local privacy paths and personal identifiers
        result = ANDROID_SCOPED_UID_PATH_REGEX.replace(result) { match ->
            "${match.groupValues[1]}<uid>${match.groupValues[3]}"
        }
        result = ANDROID_VOLUME_UUID_REGEX.replace(result) { match ->
            "${match.groupValues[1]}<vol>${match.groupValues[3]}"
        }
        result = HOST_USER_HOME_WIN_REGEX.replace(result) { match ->
            "${match.groupValues[1]}<user>"
        }
        result = HOST_USER_HOME_UNIX_REGEX.replace(result) { match ->
            "${match.groupValues[1]}<user>"
        }
        result = EMAIL_REGEX.replace(result, "<EMAIL>")
        result = CN_PHONE_REGEX.replace(result, "<PHONE>")
        return result
    }

    /**
     * Redacts and truncates an individual log payload or message.
     */
    fun redactPayload(input: String, maxChars: Int = DEFAULT_MAX_PAYLOAD_CHARS): String {
        if (input.isEmpty()) return input
        val effectiveLimit = maxChars.coerceAtLeast(16)
        val preTrimmed = if (input.length > effectiveLimit * 4) {
            input.substring(0, effectiveLimit * 4)
        } else {
            input
        }
        val redacted = redact(preTrimmed)
        return truncateWithMarker(redacted, originalLength = input.length, maxChars = effectiveLimit)
    }

    /**
     * Truncates a string to [maxChars] without redaction.
     */
    fun truncatePayload(input: String, maxChars: Int = DEFAULT_MAX_PAYLOAD_CHARS): String {
        if (input.isEmpty()) return input
        val effectiveLimit = maxChars.coerceAtLeast(16)
        return truncateWithMarker(input, originalLength = input.length, maxChars = effectiveLimit)
    }

    /**
     * Redacts and truncates a [Throwable] stack trace to bounded lines and characters.
     */
    fun redactStackTrace(
        throwable: Throwable,
        maxLines: Int = DEFAULT_MAX_STACKTRACE_LINES,
        maxChars: Int = DEFAULT_MAX_STACKTRACE_CHARS
    ): String {
        return redactStackTrace(
            stackTraceText = throwable.stackTraceToString(),
            maxLines = maxLines,
            maxChars = maxChars
        )
    }

    /**
     * Redacts and truncates a raw stack trace string to bounded lines and characters.
     */
    fun redactStackTrace(
        stackTraceText: String,
        maxLines: Int = DEFAULT_MAX_STACKTRACE_LINES,
        maxChars: Int = DEFAULT_MAX_STACKTRACE_CHARS
    ): String {
        if (stackTraceText.isEmpty()) return stackTraceText
        val lineLimit = maxLines.coerceAtLeast(1)
        val charLimit = maxChars.coerceAtLeast(32)
        val lines = stackTraceText.lineSequence().toList()
        val kept = if (lines.size > lineLimit) {
            lines.take(lineLimit).joinToString("\n") + "\n...[TRUNCATED ${lines.size - lineLimit} lines]"
        } else {
            stackTraceText
        }
        return truncateWithMarker(
            text = redact(kept),
            originalLength = stackTraceText.length,
            maxChars = charLimit
        )
    }

    /**
     * Deterministic short SHA-256 mask suitable for correlating repeated UIDs without leaking PII.
     */
    fun maskHash(raw: String, prefix: String = "UID"): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
        val hex = buildString(UID_HASH_HEX_LEN) {
            for (i in 0 until (UID_HASH_HEX_LEN / 2)) {
                val byte = digest[i].toInt() and 0xFF
                append("0123456789abcdef"[byte ushr 4])
                append("0123456789abcdef"[byte and 0x0F])
            }
        }
        return "<$prefix#$hex>"
    }

    private fun isAlreadyMasked(value: String): Boolean =
        value == REDACTED || (value.startsWith("<UID#") && value.endsWith(">"))

    private fun truncateWithMarker(text: String, originalLength: Int, maxChars: Int): String {
        if (text.length <= maxChars && originalLength <= maxChars) return text
        if (text.length <= maxChars) {
            return "$text...[TRUNCATED ${originalLength}c]"
        }
        val marker = "...[TRUNCATED ${originalLength}c]"
        val keep = (maxChars - marker.length).coerceAtLeast(0)
        return if (keep == 0) marker.take(maxChars) else text.substring(0, keep) + marker
    }
}
