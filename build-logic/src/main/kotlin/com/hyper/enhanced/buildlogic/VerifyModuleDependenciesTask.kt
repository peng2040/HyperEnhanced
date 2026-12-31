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

    /** All subproject paths (e.g. ":app", ":core:root", ":features:superlyric:shared"). */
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
     * Explicit transition whitelist of exact violation keys.
     * In the final unidirectional architecture this MUST stay empty.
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

        // (b), (c), (d) Strict 5-layer unidirectional & dual-track domain isolation on direct edges
        for (from in projects) {
            val fromLayer = classifyLayer(from)
            val fromBase = classifyL0Base(from)
            val fromDomain = classifyBusinessDomain(from)
            val directDeps = edges[from].orEmpty().sorted()

            if (fromLayer == Layer.CONTAINER) {
                if (directDeps.isNotEmpty()) {
                    record(
                        "CONTAINER|$from",
                        "Container project $from must not declare direct dependencies: $directDeps"
                    )
                }
                continue
            }

            if (fromLayer == Layer.UNKNOWN) {
                record(
                    "UNCLASSIFIED|$from",
                    "Module $from is not classified into the 5-layer architecture; update VerifyModuleDependenciesTask."
                )
                continue
            }

            for (to in directDeps) {
                val toLayer = classifyLayer(to)
                val toBase = classifyL0Base(to)
                val toDomain = classifyBusinessDomain(to)

                // (c) L0 capability bases have 0 mutual deps; only allowed -> :core:contract / :core:logging
                if (fromBase != null) {
                    val allowedCore = to == ":core:contract" || to == ":core:logging"
                    if (!allowedCore) {
                        if (toBase != null && toBase != fromBase) {
                            record(
                                "L0_BASE|$from->$to",
                                "L0 base '$fromBase' ($from) must not depend on L0 base '$toBase' ($to)"
                            )
                        } else {
                            record(
                                "L0_BASE|$from->$to",
                                "L0 base '$fromBase' ($from) may only depend on :core:contract/:core:logging, found $to ($toLayer)"
                            )
                        }
                    }
                    continue
                }

                // (b) Strict per-layer direct edge allow-list matching final L0..L4 DAG
                val allowed = isDirectEdgeAllowed(
                    from = from,
                    fromLayer = fromLayer,
                    fromDomain = fromDomain,
                    to = to,
                    toLayer = toLayer,
                    toDomain = toDomain
                )
                if (!allowed) {
                    record(
                        "LAYER|$from->$to",
                        "Forbidden dependency $fromLayer ($from) -> $toLayer ($to)"
                    )
                }

                // (d) Horizontal business domain isolation
                if ((fromLayer == Layer.L2_BIZ_DOMAIN || fromLayer == Layer.L2_BIZ_HOOK) &&
                    (toLayer == Layer.L2_BIZ_DOMAIN || toLayer == Layer.L2_BIZ_HOOK)
                ) {
                    if (fromDomain != toDomain) {
                        record(
                            "DOMAIN_X|$from->$to",
                            "Cross-domain horizontal dependency forbidden: $from ($fromDomain) -> $to ($toDomain)"
                        )
                    } else if (fromLayer != toLayer) {
                        record(
                            "DOMAIN_TRACK_X|$from->$to",
                            "Domain/Hook track coupling forbidden within '$fromDomain': $from ($fromLayer) -> $to ($toLayer)"
                        )
                    }
                }
            }

            // Direct external dependency guards on :features:*:domain (0 libsu, 0 Compose/MIUIX, 0 Xposed/DexKit)
            if (fromLayer == Layer.L2_BIZ_DOMAIN) {
                for (coord in externals[from].orEmpty().sorted()) {
                    if (isForbiddenForDomainExternal(coord)) {
                        record(
                            "DOMAIN_FORBIDDEN_EXT|$from->$coord",
                            "Business domain module $from must not depend on $coord"
                        )
                    }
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

        // (g) :features:superlyric must not expose internal 7 submodules via api(project(...))
        if (":features:superlyric" in projects) {
            for (apiTarget in apiEdges[":features:superlyric"].orEmpty().sorted()) {
                if (apiTarget.startsWith(":features:superlyric:")) {
                    record(
                        "SUPERLYRIC_API|:features:superlyric->$apiTarget",
                        "SuperLyric umbrella :features:superlyric must not expose internal module $apiTarget via api(project(...))"
                    )
                }
            }
        }

        // (h) Production :app must not pull in :data:template
        if (":app" in projects) {
            val appReachable = reachableProjects(":app", transitiveEdges)
            if (":data:template" in appReachable) {
                record(
                    "APP_FORBIDDEN_MOD|:app~>:data:template",
                    "Production :app must not depend on :data:template"
                )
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
            logger.lifecycle("[verifyModuleDependencies] Transition whitelist hits:")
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

    private fun isDirectEdgeAllowed(
        from: String,
        fromLayer: Layer,
        fromDomain: String?,
        to: String,
        toLayer: Layer,
        toDomain: String?
    ): Boolean {
        if ("$from->$to" in ALLOWED_CONTROLLED_EDGES) return true

        return when (fromLayer) {
            Layer.L0_CORE -> from == ":core:logging" && to == ":core:contract"
            Layer.L0_BASE -> to == ":core:contract" || to == ":core:logging"
            Layer.L1_PLATFORM -> toLayer == Layer.L0_CORE || toLayer == Layer.L0_BASE
            Layer.L2_DATA -> to in DATA_ALLOWED_L0_DEPS
            Layer.L2_UI -> to in UI_ALLOWED_DEPS
            Layer.L2_BIZ_DOMAIN -> to in BIZ_DOMAIN_ALLOWED_DEPS
            Layer.L2_BIZ_HOOK -> {
                val isSuperLyricInternal = fromDomain == "superlyric" &&
                    toDomain == "superlyric" &&
                    to.startsWith(":features:superlyric:")
                isSuperLyricInternal || to in BIZ_HOOK_ALLOWED_DEPS
            }
            Layer.L3_ENTRY -> {
                to in ENTRY_ALLOWED_CORE_AND_PLATFORM ||
                    (toLayer == Layer.L2_BIZ_HOOK && !to.startsWith(":features:superlyric:"))
            }
            Layer.L4_APP -> to != ":data:template" && toLayer != Layer.L4_APP && toLayer != Layer.L4_APP_UI
            Layer.L4_APP_UI -> to in APP_UI_ALLOWED_DEPS
            Layer.CONTAINER, Layer.UNKNOWN -> false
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
        L4_APP,
        L4_APP_UI,
        L3_ENTRY,
        L2_UI,
        L2_BIZ_DOMAIN,
        L2_BIZ_HOOK,
        L2_DATA,
        L1_PLATFORM,
        L0_BASE,
        L0_CORE,
        CONTAINER,
        UNKNOWN
    }

    private fun classifyLayer(path: String): Layer = when {
        path in CONTAINER_PROJECTS -> Layer.CONTAINER
        path == ":app" -> Layer.L4_APP
        path == ":app-ui" -> Layer.L4_APP_UI
        path == ":entry-xposed" || path == ":entry-xposed-public" -> Layer.L3_ENTRY
        path == ":ui:shell" || path == ":ui:debug" -> Layer.L2_UI
        path == ":data:api" || path == ":data:local" || path == ":data:template" -> Layer.L2_DATA
        path == ":platform:hook-catalog" || path == ":platform:root-api" || path == ":platform:diagnostics" -> Layer.L1_PLATFORM
        path == ":core:contract" || path == ":core:logging" -> Layer.L0_CORE
        classifyL0Base(path) != null -> Layer.L0_BASE
        path.startsWith(":features:") && path.endsWith(":domain") -> Layer.L2_BIZ_DOMAIN
        isFeatureHookModule(path) -> Layer.L2_BIZ_HOOK
        else -> Layer.UNKNOWN
    }

    private fun classifyL0Base(path: String): String? = when (path) {
        ":core:root" -> "root"
        ":core:hook-java" -> "hook-java"
        ":native-runtime" -> "native-runtime"
        ":core:ics" -> "ics"
        ":core:design" -> "design"
        ":core:mcp" -> "mcp"
        else -> null
    }

    private fun classifyBusinessDomain(path: String): String? = when {
        path.startsWith(":features:") -> path.removePrefix(":features:").substringBefore(':')
        else -> null
    }

    private fun isFeatureHookModule(path: String): Boolean {
        return (path.startsWith(":features:") && path.endsWith(":hook")) ||
            path == ":features:passkey" ||
            path == ":features:fanqie" ||
            path == ":features:coolapk" ||
            path == ":features:bilibili" ||
            path == ":features:system-tweaks" ||
            path == ":features:systemui-icons" ||
            path == ":features:superlyric" ||
            path.startsWith(":features:superlyric:")
    }

    private fun isHookModule(path: String): Boolean {
        return path == ":entry-xposed" ||
            path == ":entry-xposed-public" ||
            path == ":core:hook-java" ||
            isFeatureHookModule(path)
    }

    private fun isForbiddenForUiProject(path: String): Boolean {
        return path.startsWith(":features:") ||
            path.startsWith(":platform:") ||
            path.startsWith(":entry-") ||
            path == ":data:local" ||
            path == ":core:root" ||
            path == ":core:hook-java" ||
            path == ":core:mcp" ||
            path == ":native-runtime"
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
        return path == ":core:design" ||
            path == ":core:root" ||
            path == ":platform:root-api" ||
            path == ":core:mcp" ||
            path.startsWith(":ui:") ||
            (path.startsWith(":features:") && path.endsWith(":domain"))
    }

    private fun isForbiddenForHookExternal(coord: String): Boolean {
        val lower = coord.lowercase()
        return lower.contains("androidx.compose") ||
            lower.contains("top.yukonga.miuix") ||
            lower.contains("libsu")
    }

    private fun isForbiddenForDomainExternal(coord: String): Boolean {
        val lower = coord.lowercase()
        return lower.contains("libsu") ||
            lower.contains("libxposed") ||
            lower.contains("dexkit") ||
            lower.contains("shadowhook") ||
            lower.contains("androidx.compose") ||
            lower.contains("top.yukonga.miuix")
    }

    private companion object {
        val CONTAINER_PROJECTS = setOf(
            ":core",
            ":platform",
            ":data",
            ":ui",
            ":features",
            ":features:calendar",
            ":features:xiaoai",
            ":features:reminder",
            ":features:intentresolver"
        )

        val ALLOWED_CONTROLLED_EDGES = setOf(
            // :platform:diagnostics aggregates health status definitions registered in :platform:hook-catalog
            ":platform:diagnostics->:platform:hook-catalog",
            // Data implementations depend on :data:api
            ":data:local->:data:api",
            ":data:template->:data:api",
            // First-party publicStable entry only pulls in SuperLyric system service (no music player hooks)
            ":entry-xposed-public->:features:superlyric:system-plugin"
        )

        val DATA_ALLOWED_L0_DEPS = setOf(
            ":core:contract",
            ":core:logging",
            ":core:ics"
        )

        val UI_ALLOWED_DEPS = setOf(
            ":data:api",
            ":core:design",
            ":core:contract",
            ":core:logging"
        )

        val BIZ_DOMAIN_ALLOWED_DEPS = setOf(
            ":platform:root-api",
            ":core:contract",
            ":core:logging",
            ":core:ics"
        )

        val BIZ_HOOK_ALLOWED_DEPS = setOf(
            ":core:hook-java",
            ":core:contract",
            ":core:logging"
        )

        val ENTRY_ALLOWED_CORE_AND_PLATFORM = setOf(
            ":core:contract",
            ":core:logging",
            ":core:hook-java",
            ":platform:hook-catalog"
        )

        val APP_UI_ALLOWED_DEPS = setOf(
            ":ui:shell",
            ":ui:debug",
            ":data:api",
            ":data:template",
            ":core:design",
            ":core:contract",
            ":core:logging"
        )
    }
}
