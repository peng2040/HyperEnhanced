package com.hyper.enhanced.logging

/**
 * Redacts sensitive tokens, cookies, authorization headers, query parameters,
 * and user-identifying path segments before logs are buffered or exported.
 */
object LogRedactor {
    private const val REDACTED = "<REDACTED>"

    private val AUTH_SCHEME_REGEX = Regex(
        """(?i)\b(Bearer|Basic)\s+[A-Za-z0-9._~+/=-]{6,}"""
    )

    private val HEADER_REGEX = Regex(
        """(?i)\b(authorization|cookie|set-cookie|x-auth-token|x-access-token)\s*[:=]\s*([^\r\n]+)"""
    )

    private val JSON_SECRET_REGEX = Regex(
        """(?i)"(token|access_token|accessToken|refresh_token|refreshToken|id_token|idToken|cookie|authorization|session|sessionid|session_id|jsessionid|serviceToken|passToken|password|passwd|secret|api_key|apiKey)"\s*:\s*"([^"]*)""""
    )

    private val KV_SECRET_REGEX = Regex(
        """(?i)([?&;\s]|^)(token|access_token|accessToken|refresh_token|refreshToken|id_token|idToken|cookie|session|sessionid|session_id|jsessionid|serviceToken|passToken|password|passwd|secret|api_key|apiKey)=([^&\s;,"']+)"""
    )

    private val ANDROID_USER_PATH_REGEX = Regex("""(/data/user/)(\d+)(/)""")
    private val ANDROID_USER_DE_PATH_REGEX = Regex("""(/data/user_de/)(\d+)(/)""")
    private val STORAGE_EMULATED_REGEX = Regex("""(/storage/emulated/)(\d+)(/)""")
    private val HOST_USER_HOME_WIN_REGEX = Regex("""(?i)([A-Z]:\\Users\\)([^\\/\s]+)""")
    private val HOST_USER_HOME_UNIX_REGEX = Regex("""(/(?:home|Users)/)([^/\s]+)""")

    fun redact(input: String): String {
        if (input.isEmpty()) return input
        var result = input
        result = JSON_SECRET_REGEX.replace(result) { match ->
            """"${match.groupValues[1]}":"$REDACTED""""
        }
        result = HEADER_REGEX.replace(result) { match ->
            "${match.groupValues[1]}: $REDACTED"
        }
        result = AUTH_SCHEME_REGEX.replace(result) { match ->
            "${match.groupValues[1]} $REDACTED"
        }
        result = KV_SECRET_REGEX.replace(result) { match ->
            "${match.groupValues[1]}${match.groupValues[2]}=$REDACTED"
        }
        result = ANDROID_USER_PATH_REGEX.replace(result) { match ->
            "${match.groupValues[1]}<uid>${match.groupValues[3]}"
        }
        result = ANDROID_USER_DE_PATH_REGEX.replace(result) { match ->
            "${match.groupValues[1]}<uid>${match.groupValues[3]}"
        }
        result = STORAGE_EMULATED_REGEX.replace(result) { match ->
            "${match.groupValues[1]}<uid>${match.groupValues[3]}"
        }
        result = HOST_USER_HOME_WIN_REGEX.replace(result) { match ->
            "${match.groupValues[1]}<user>"
        }
        result = HOST_USER_HOME_UNIX_REGEX.replace(result) { match ->
            "${match.groupValues[1]}<user>"
        }
        return result
    }
}
