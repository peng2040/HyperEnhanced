package com.hyper.enhanced.intentresolver.hook

/**
 * Pure JVM helpers for IntentResolver panel sorting and debug label formatting.
 */
internal object IntentResolverUiLogic {

    /**
     * Compares two target package names against the user-ordered [pinned] list.
     * Returns `null` when neither package is pinned (caller should fall back to original comparator).
     */
    fun compareByPinnedPackages(pkgA: String?, pkgB: String?, pinned: List<String>): Int? {
        if (pinned.isEmpty()) return null
        val indexA = if (pkgA.isNullOrBlank()) -1 else pinned.indexOf(pkgA)
        val indexB = if (pkgB.isNullOrBlank()) -1 else pinned.indexOf(pkgB)
        return when {
            indexA >= 0 && indexB >= 0 -> indexA.compareTo(indexB)
            indexA >= 0 -> -1
            indexB >= 0 -> 1
            else -> null
        }
    }

    /**
     * Stably reorders [items] so packages appearing in [pinned] come first in exact user order,
     * while preserving the relative order of both pinned-duplicate targets and unpinned targets.
     */
    fun <T> reorderByPinnedPackages(
        items: List<T>,
        pinned: List<String>,
        packageExtractor: (T) -> String?
    ): List<T> {
        if (items.size <= 1 || pinned.isEmpty()) return items
        val rankByPkg = HashMap<String, Int>(pinned.size)
        pinned.forEachIndexed { idx, pkg ->
            val trimmed = pkg.trim()
            if (trimmed.isNotEmpty() && trimmed !in rankByPkg) {
                rankByPkg[trimmed] = idx
            }
        }
        if (rankByPkg.isEmpty()) return items
        val pinnedBuckets = Array<MutableList<T>?>(pinned.size) { null }
        val rest = ArrayList<T>(items.size)
        var anyPinned = false
        for (item in items) {
            val pkg = packageExtractor(item)
            val rank = if (pkg != null) rankByPkg[pkg] else null
            if (rank != null) {
                anyPinned = true
                val bucket = pinnedBuckets[rank] ?: ArrayList<T>().also { pinnedBuckets[rank] = it }
                bucket.add(item)
            } else {
                rest.add(item)
            }
        }
        if (!anyPinned) return items
        val result = ArrayList<T>(items.size)
        for (bucket in pinnedBuckets) {
            if (bucket != null) result.addAll(bucket)
        }
        result.addAll(rest)
        return result
    }

    fun formatTargetDebugLabel(
        originalLabel: String,
        packageName: String?,
        activityName: String?
    ): String {
        val pkg = packageName?.trim().orEmpty()
        if (pkg.isEmpty()) return originalLabel
        val shortActivity = formatShortActivity(pkg, activityName)
        val suffix = if (shortActivity.isNotEmpty()) "$pkg/$shortActivity" else pkg
        val base = originalLabel.trim()
        return if (base.isEmpty()) suffix else "$base\n$suffix"
    }

    fun formatShortActivity(packageName: String, activityName: String?): String {
        val raw = activityName?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        return when {
            raw.startsWith("$packageName.") -> raw.removePrefix(packageName)
            raw.contains('.') -> raw.substringAfterLast('.')
            else -> raw
        }
    }

    fun formatIntentDebugSummary(
        action: String?,
        scheme: String?,
        dataUri: String?,
        mimeType: String?,
        callerPackage: String?,
        flags: Int
    ): String {
        val lines = ArrayList<String>(5)
        lines.add("Action: ${action?.ifBlank { "(none)" } ?: "(none)"}")
        val schemePart = scheme?.takeIf { it.isNotBlank() }
        val dataPart = dataUri?.takeIf { it.isNotBlank() }
        when {
            schemePart != null && dataPart != null -> lines.add("Data: [$schemePart] ${dataPart.take(180)}")
            schemePart != null -> lines.add("Scheme: $schemePart")
            dataPart != null -> lines.add("Data: ${dataPart.take(180)}")
        }
        if (!mimeType.isNullOrBlank()) {
            lines.add("Type: $mimeType")
        }
        lines.add("Caller: ${callerPackage?.ifBlank { "(unknown)" } ?: "(unknown)"}  Flags: 0x${flags.toString(16)}")
        return lines.joinToString("\n")
    }
}
