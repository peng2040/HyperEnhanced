package com.hyper.enhanced.intentresolver.hook

/**
 * Pure Kotlin tracking parameter stripper for `http`/`https` share & open URLs.
 * Preserves fragment, scheme, authority, path, and all non-tracking query parameters.
 */
object TrackingUrlCleaner {

    private val TRACKING_EXACT_KEYS: Set<String> = setOf(
        "spm",
        "spm_id_from",
        "from_spmid",
        "vd_source",
        "share_source",
        "share_medium",
        "share_plat",
        "share_session_id",
        "share_tag",
        "share_times",
        "share_from",
        "share_from_pc",
        "share_token",
        "si",
        "igshid",
        "igsh",
        "fbclid",
        "gclid",
        "dclid",
        "gbraid",
        "wbraid",
        "msclkid",
        "mc_cid",
        "mc_eid",
        "ref_src",
        "ref_url",
        "buvid",
        "is_story_h5",
        "mid",
        "unique_k",
        "plat_id",
        "bbid",
        "ts"
    )

    private val TRACKING_PREFIXES: List<String> = listOf(
        "utm_"
    )

    fun isTrackingKey(rawKey: String): Boolean {
        val key = rawKey.trim().lowercase()
        if (key.isEmpty()) return false
        if (key in TRACKING_EXACT_KEYS) return true
        return TRACKING_PREFIXES.any { key.startsWith(it) }
    }

    /**
     * Returns the cleaned URL string, or the original string if unchanged / non-HTTP(S).
     */
    fun cleanUrl(rawUrl: String): String {
        val lower = rawUrl.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return rawUrl

        val hashIdx = rawUrl.indexOf('#')
        val withoutFragment = if (hashIdx >= 0) rawUrl.substring(0, hashIdx) else rawUrl
        val fragment = if (hashIdx >= 0) rawUrl.substring(hashIdx) else ""

        val qIdx = withoutFragment.indexOf('?')
        if (qIdx < 0 || qIdx == withoutFragment.lastIndex) return rawUrl

        val base = withoutFragment.substring(0, qIdx)
        val query = withoutFragment.substring(qIdx + 1)
        if (query.isEmpty()) return rawUrl

        val parts = query.split('&')
        val kept = ArrayList<String>(parts.size)
        var removed = false
        for (part in parts) {
            if (part.isEmpty()) continue
            val eqIdx = part.indexOf('=')
            val key = if (eqIdx >= 0) part.substring(0, eqIdx) else part
            if (isTrackingKey(key)) {
                removed = true
            } else {
                kept.add(part)
            }
        }
        if (!removed) return rawUrl
        return if (kept.isEmpty()) "$base$fragment" else "$base?${kept.joinToString("&")}$fragment"
    }
}
