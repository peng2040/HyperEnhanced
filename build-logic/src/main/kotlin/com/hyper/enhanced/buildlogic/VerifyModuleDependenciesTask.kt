package com.hyper.enhanced.buildlogic

import java.util.ArrayDeque
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

@DisableCachingByDefault(because = "Static architecture dependency verification")
abstract class VerifyModuleDependenciesTask : DefaultTask() {

    /** All subproject paths (e.g. ":app", ":core-root", ":feature-superlyric:shared"). */
    @get:Input
    abstract val allProjects: ListProperty<String>

    /** Project path -> list of direct project dependency paths across api/implementation/compileOnly/runtimeOnly. */
    @get:Input
    abstract val projectEdges: MapProperty<String, List<String>>

    /** Project path -> list of direct project dependency paths declared specifically on `api`. */
    @get:Input
    abstract val apiProjectEdges: MapProperty<String, List<String>>

    /** Project path -> list of direct external dependency coordinates ("group:artifact"). */
    @get:Input
    abstract val externalDeps: MapProperty<String, List<String>>

    /** Transitive edges followed when checking transitive forbidden rules (api/implementation/runtimeOnly/compileOnly). */
    @get:Input
    abstract val transitiveProjectEdges: MapProperty<String, List<String>>

    /**
     * Explicit Wave 0 transition whitelist of exact violation keys.
     * Each subsequent milestone must shrink this list to empty.
     */
    @get:Input
    abstract val transitionWhitelist: ListProperty<String>

    @TaskAction
    fun verify() {
        val projects = allProjects.get().sorted()
        val edges = projectEdges.get()
        val apiEdges = apiProjectEdges.get()
        val externals = externalDeps.get()
        val transitiveEdges = transitiveProjectEdges.get()
        val whitelist = transitionWhitelist.get().toSet()

        val violations = linkedMapOf<String, String>()

        fun record(key: String, detail: String) {
            violations.putIfAbsent(key, detail)
        }

        // (a) Strict DAG (0 cycles)
        detectCycles(projects, edges).forEach { cycle ->
            val key = "DAG|${cycle.joinToString("->")}"
            record(key, "Cycle detected: ${cycle.joinToString(" -> ")}")
        }

        // (b), (c), (d) Layering & domain isolation on direct edges
        for (from in projects) {
            val fromLayer = classifyLayer(from)
            val fromBase = classifyL0Base(from)
            val fromDomain = classifyBusinessDomain(from)
            for (to in edges[from].orEmpty().sorted()) {
                val toLayer = classifyLayer(to)
                val toBase = classifyL0Base(to)
                val toDomain = classifyBusinessDomain(to)

                // (c) L0 capability bases have 0 mutual deps; only allowed -> :core:contract / :core:logging
                if (fromBase != null) {
                    val allowedL1 = to == ":core:contract" || to == ":core:logging"
                    val isSelfSubmodule = fromDomain != null && fromDomain == toDomain
                    if (!allowedL1 && !isSelfSubmodule) {
                        if (toBase != null && toBase != fromBase) {
                            record(
                                "L0_BASE|$from->$to",
                                "L0 base '$fromBase' ($from) must not depend on L0 base '$toBase' ($to)"
                            )
                        } else if (toLayer != Layer.L1) {
                            record(
                                "L0_BASE|$from->$to",
                                "L0 base '$fromBase' ($from) may only depend on :core:contract/:core:logging, found $to ($toLayer)"
                            )
                        }
                    }
                }

                // (b) Strict 5-layer unidirectional
                if (fromLayer != Layer.UNKNOWN && toLayer != Layer.UNKNOWN && fromBase == null) {
                    val sameDomain = fromDomain != null && fromDomain == toDomain
                    val allowed = sameDomain || when (fromLayer) {
                        Layer.L4 -> toLayer in setOf(Layer.L3, Layer.L2_UPPER, Layer.L2_LOWER, Layer.L1, Layer.L0)
                        Layer.L3 -> toLayer in setOf(Layer.L2_UPPER, Layer.L2_LOWER, Layer.L1, Layer.L0)
                        Layer.L2_UPPER -> toLayer in setOf(Layer.L2_LOWER, Layer.L1, Layer.L0)
                        Layer.L2_LOWER -> toLayer == Layer.L0
                        Layer.L1 -> toLayer == Layer.L0
                        Layer.L0 -> toLayer == Layer.L1
                        Layer.UNKNOWN -> true
                    }
                    if (!allowed) {
                        record(
                            "LAYER|$from->$to",
                            "Layer violation $fromLayer ($from) -> $toLayer ($to)"
                        )
                    }
                }

                // (d) L2 business domains 0 horizontal deps; UI domain & business domain 0 horizontal deps
                if (fromLayer == Layer.L2_LOWER && toLayer == Layer.L2_LOWER && fromDomain != toDomain) {
                    record(
                        "DOMAIN_X|$from->$to",
                        "Business domain horizontal dependency forbidden: $from -> $to"
                    )
                }
                if (fromLayer == Layer.L2_UPPER && (toLayer == Layer.L2_UPPER || toLayer == Layer.L2_LOWER)) {
                    record(
                        "UI_X|$from->$to",
                        "UI domain must not depend on another UI or business domain: $from -> $to"
                    )
                }
            }
        }

        // (e) :ui:* and :app-ui transitive forbidden dependencies
        for (mod in projects.filter { it == ":app-ui" || it.startsWith(":ui:") }) {
            val reachable = reachableProjects(mod, transitiveEdges)
            for (dep in reachable.sorted()) {
                if (isForbiddenForUiProject(dep)) {
                    record(
                        "UI_FORBIDDEN_MOD|$mod~>$dep",
                        "UI module $mod transitively depends on forbidden project $dep"
                    )
                }
            }
            val reachableWithSelf = listOf(mod) + reachable
            for (holder in reachableWithSelf.sorted()) {
                for (coord in externals[holder].orEmpty().sorted()) {
                    if (isForbiddenForUiExternal(coord)) {
                        record(
                            "UI_FORBIDDEN_EXT|$mod~>$coord",
                            "UI module $mod transitively depends on forbidden artifact $coord (via $holder)"
                        )
                    }
                }
            }
        }

        // (f) :entry-xposed and all Hook modules transitive forbidden dependencies
        for (mod in projects.filter { isHookModule(it) }) {
            val reachable = reachableProjects(mod, transitiveEdges)
            for (dep in reachable.sorted()) {
                if (isForbiddenForHookProject(dep)) {
                    record(
                        "HOOK_FORBIDDEN_MOD|$mod~>$dep",
                        "Hook module $mod transitively depends on forbidden project $dep"
                    )
                }
            }
            val reachableWithSelf = listOf(mod) + reachable
            for (holder in reachableWithSelf.sorted()) {
                for (coord in externals[holder].orEmpty().sorted()) {
                    if (isForbiddenForHookExternal(coord)) {
                        record(
                            "HOOK_FORBIDDEN_EXT|$mod~>$coord",
                            "Hook module $mod transitively depends on forbidden artifact $coord (via $holder)"
                        )
                    }
                }
            }
        }

        // (g) :features:superlyric / :feature-superlyric forbid api(project(...)) exposing internal 7 submodules
        for (umbrella in listOf(":features:superlyric", ":feature-superlyric")) {
            if (umbrella in projects) {
                for (apiTarget in apiEdges[umbrella].orEmpty().sorted()) {
                    if (apiTarget.startsWith("$umbrella:")) {
                        record(
                            "SUPERLYRIC_API|$umbrella->$apiTarget",
                            "SuperLyric umbrella $umbrella must not expose internal module $apiTarget via api(project(...))"
                        )
                    }
                }
            }
        }

        val whitelistedHits = violations.filterKeys { it in whitelist }
        val unexpected = violations.filterKeys { it !in whitelist }
        val staleWhitelist = whitelist.filter { it !in violations.keys }.sorted()

        logger.lifecycle(
            "[verifyModuleDependencies] Scanned ${projects.size} modules, " +
                "${whitelistedHits.size} whitelisted baseline violation(s), " +
                "${unexpected.size} unexpected violation(s), " +
                "${staleWhitelist.size} stale whitelist entry(ies)."
        )

        if (whitelistedHits.isNotEmpty()) {
            logger.lifecycle("[verifyModuleDependencies] Transition whitelist (Wave 0 baseline debt):")
            whitelistedHits.forEach { (key, detail) ->
                logger.lifecycle("  [TRANSITION-WHITELIST] $key — $detail")
            }
        }

        if (staleWhitelist.isNotEmpty()) {
            logger.lifecycle("[verifyModuleDependencies] Whitelist entries already resolved (safe to remove):")
            staleWhitelist.forEach { key ->
                logger.lifecycle("  [WHITELIST-STALE] $key")
            }
        }

        if (unexpected.isNotEmpty()) {
            val message = buildString {
                appendLine("Module dependency guard failed with ${unexpected.size} unexpected violation(s):")
                unexpected.forEach { (key, detail) ->
                    appendLine("  [$key] $detail")
                }
            }
            throw GradleException(message)
        }
    }

    private fun detectCycles(
        nodes: List<String>,
        edges: Map<String, List<String>>
    ): List<List<String>> {
        val state = HashMap<String, Int>() // 0=unvisited, 1=visiting, 2=done
        val stack = ArrayList<String>()
        val cycles = LinkedHashSet<List<String>>()

        fun dfs(node: String) {
            state[node] = 1
            stack.add(node)
            for (next in edges[node].orEmpty().sorted()) {
                when (state[next] ?: 0) {
                    1 -> {
                        val idx = stack.indexOf(next)
                        if (idx >= 0) {
                            cycles.add(stack.subList(idx, stack.size).toList() + next)
                        }
                    }
                    0 -> dfs(next)
                }
            }
            stack.removeAt(stack.lastIndex)
            state[node] = 2
        }

        for (node in nodes) {
            if ((state[node] ?: 0) == 0) {
                dfs(node)
            }
        }
        return cycles.toList()
    }

    private fun reachableProjects(
        start: String,
        edges: Map<String, List<String>>
    ): Set<String> {
        val visited = LinkedHashSet<String>()
        val queue = ArrayDeque<String>()
        for (next in edges[start].orEmpty()) {
            if (visited.add(next)) queue.add(next)
        }
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (next in edges[current].orEmpty()) {
                if (next != start && visited.add(next)) {
                    queue.add(next)
                }
            }
        }
        return visited
    }

    private enum class Layer {
        L4,
        L3,
        L2_UPPER,
        L2_LOWER,
        L1,
        L0,
        UNKNOWN
    }

    private fun classifyLayer(path: String): Layer = when {
        path == ":app" || path == ":app-ui" || path == ":entry-xposed" || path.startsWith(":entry-") -> Layer.L4
        path.startsWith(":platform:") || path.startsWith(":data:") || path.startsWith(":bridge:") || path.startsWith(":orchestrator:") -> Layer.L3
        path.startsWith(":ui:") -> Layer.L2_UPPER
        path.startsWith(":features:") || path.startsWith(":feature-") -> Layer.L2_LOWER
        path == ":core:contract" || path == ":core:logging" || path == ":core:model" || path == ":core:common" -> Layer.L1
        classifyL0Base(path) != null -> Layer.L0
        else -> Layer.UNKNOWN
    }

    private fun classifyL0Base(path: String): String? = when (path) {
        ":core:root", ":core-root" -> "root"
        ":core:hook-java", ":core-hook" -> "hook-java"
        ":native-runtime", ":core:native-runtime" -> "native-runtime"
        ":core:ics", ":core-ics" -> "ics"
        ":core:design", ":core-design" -> "design"
        else -> null
    }

    private fun classifyBusinessDomain(path: String): String? = when {
        path.startsWith(":features:") -> path.removePrefix(":features:").substringBefore(':')
        path.startsWith(":feature-") -> path.removePrefix(":feature-").substringBefore(':')
        else -> null
    }

    private fun isHookModule(path: String): Boolean {
        return path == ":entry-xposed" ||
            path == ":core-hook" ||
            path == ":core:hook-java" ||
            path == ":feature-passkey" || path.startsWith(":features:passkey") ||
            path == ":feature-fanqie" || path.startsWith(":features:fanqie") ||
            path == ":feature-superlyric" || path.startsWith(":feature-superlyric:") ||
            path == ":features:superlyric" || path.startsWith(":features:superlyric:")
    }

    private fun isForbiddenForUiProject(path: String): Boolean {
        return path.startsWith(":features:") ||
            path.startsWith(":feature-") ||
            path.startsWith(":platform:") ||
            path.startsWith(":entry-") ||
            path == ":data:local" ||
            path == ":core:root" || path == ":core-root" ||
            path == ":core:hook-java" || path == ":core-hook" ||
            path == ":native-runtime" || path == ":core:native-runtime"
    }

    private fun isForbiddenForUiExternal(coord: String): Boolean {
        val lower = coord.lowercase()
        return lower.contains("libsu") ||
            lower.contains("libxposed") ||
            lower.contains("dexkit") ||
            lower.contains("shadowhook") ||
            lower.contains("okhttp") ||
            lower.contains("superlyricapi")
    }

    private fun isForbiddenForHookProject(path: String): Boolean {
        return path == ":core:design" || path == ":core-design" ||
            path == ":core:root" || path == ":core-root" ||
            path == ":platform:root-api"
    }

    private fun isForbiddenForHookExternal(coord: String): Boolean {
        val lower = coord.lowercase()
        return lower.contains("androidx.compose") ||
            lower.contains("top.yukonga.miuix") ||
            lower.contains("libsu")
    }
}
