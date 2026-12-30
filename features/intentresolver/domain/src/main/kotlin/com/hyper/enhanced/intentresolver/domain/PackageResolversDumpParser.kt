package com.hyper.enhanced.intentresolver.domain

/**
 * Pure JVM parser for `dumpsys package resolvers` output.
 * Extracts all declared URI schemes and their target `package/activity` entries from
 * the `Activity Resolver Table:` -> `Schemes:` section.
 */
object PackageResolversDumpParser {

    data class ParsedSchemeTarget(
        val packageName: String,
        val activityName: String
    )

    private val SCHEME_HEADER_REGEX = Regex("""^([A-Za-z][A-Za-z0-9+.\-]*):\s*$""")
    private val COMPONENT_REGEX = Regex("""^[0-9a-fA-F]+\s+([A-Za-z0-9_.\-]+)/([A-Za-z0-9_.$\-]+)\b""")

    fun parseSchemes(lines: List<String>): Map<String, List<ParsedSchemeTarget>> {
        val result = LinkedHashMap<String, LinkedHashSet<ParsedSchemeTarget>>()
        var inActivityTable = false
        var inSchemesSection = false
        var currentScheme: String? = null
        var sectionIndent = -1

        for (rawLine in lines) {
            if (rawLine.isBlank()) continue
            val trimmed = rawLine.trim()
            val indent = rawLine.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)

            // Detect top-level resolver tables
            if (indent == 0 && trimmed.endsWith("Resolver Table:")) {
                inActivityTable = trimmed == "Activity Resolver Table:"
                inSchemesSection = false
                currentScheme = null
                sectionIndent = -1
                continue
            }
            if (indent == 0 && (trimmed.endsWith(":") && !trimmed.startsWith("Activity Resolver"))) {
                inActivityTable = false
                inSchemesSection = false
                currentScheme = null
                sectionIndent = -1
                continue
            }

            if (!inActivityTable) continue

            // Locate `Schemes:` subsection inside Activity Resolver Table
            if (trimmed == "Schemes:") {
                inSchemesSection = true
                currentScheme = null
                sectionIndent = indent
                continue
            }

            if (!inSchemesSection) continue

            // Leaving Schemes subsection when indentation drops back to or below subsection header
            if (indent <= sectionIndent) {
                inSchemesSection = false
                currentScheme = null
                sectionIndent = -1
                continue
            }

            // Detect scheme header (e.g. `    https:`)
            val headerMatch = SCHEME_HEADER_REGEX.matchEntire(trimmed)
            if (headerMatch != null) {
                currentScheme = headerMatch.groupValues[1].lowercase()
                result.getOrPut(currentScheme) { LinkedHashSet() }
                continue
            }

            val scheme = currentScheme ?: continue
            val compMatch = COMPONENT_REGEX.find(trimmed) ?: continue
            val pkg = compMatch.groupValues[1].trim()
            val rawAct = compMatch.groupValues[2].trim()
            if (pkg.isEmpty() || rawAct.isEmpty()) continue
            val fullAct = if (rawAct.startsWith(".")) "$pkg$rawAct" else rawAct
            result.getOrPut(scheme) { LinkedHashSet() }.add(
                ParsedSchemeTarget(
                    packageName = pkg,
                    activityName = fullAct
                )
            )
        }

        return result
            .filterValues { it.isNotEmpty() }
            .entries
            .sortedBy { it.key }
            .associate { (scheme, targets) ->
                scheme to targets.sortedWith(compareBy({ it.packageName }, { it.activityName }))
            }
    }
}
