package com.hyper.enhanced.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.ExternalModuleDependency
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.kotlin.dsl.register

class DependencyGuardPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        val verifyTask = target.tasks.register<VerifyModuleDependenciesTask>("verifyModuleDependencies") {
            group = "verification"
            description = "Statically verifies the 5-layer unidirectional module dependency architecture."
            transitionWhitelist.set(emptyList())
        }

        // Compose/MIUIX application shells bypass minCompileSdk 37.1/37.2 metadata check while compileSdk is 37.0.
        target.findProject(":app")?.let { AarMetadataBypass.applyTo(it) }
        target.findProject(":app-ui")?.let { AarMetadataBypass.applyTo(it) }

        target.gradle.projectsEvaluated {
            val allSubprojects = target.subprojects.sortedBy { it.path }
            val projectEdgeMap = LinkedHashMap<String, List<String>>()
            val apiProjectEdgeMap = LinkedHashMap<String, List<String>>()
            val transitiveProjectEdgeMap = LinkedHashMap<String, List<String>>()
            val externalDepMap = LinkedHashMap<String, List<String>>()

            for (sub in allSubprojects) {
                val allProjectDeps = linkedSetOf<String>()
                val apiProjectDeps = linkedSetOf<String>()
                val transitiveProjectDeps = linkedSetOf<String>()
                val extDeps = linkedSetOf<String>()

                for (cfg in sub.configurations) {
                    val isApi = cfg.name == "api"
                    val isMainDepCfg = cfg.name in MAIN_DEP_CONFIGS
                    if (!isMainDepCfg) continue

                    for (dep in cfg.dependencies) {
                        when (dep) {
                            is ProjectDependency -> {
                                val depPath = dep.path
                                allProjectDeps.add(depPath)
                                if (isApi) apiProjectDeps.add(depPath)
                                transitiveProjectDeps.add(depPath)
                            }
                            is ExternalModuleDependency -> {
                                val group = dep.group.orEmpty()
                                val name = dep.name
                                if (group.isNotEmpty() || name.isNotEmpty()) {
                                    extDeps.add("$group:$name")
                                }
                            }
                        }
                    }
                }

                projectEdgeMap[sub.path] = allProjectDeps.sorted()
                apiProjectEdgeMap[sub.path] = apiProjectDeps.sorted()
                transitiveProjectEdgeMap[sub.path] = transitiveProjectDeps.sorted()
                externalDepMap[sub.path] = extDeps.sorted()
            }

            verifyTask.configure {
                allProjects.set(allSubprojects.map { it.path })
                projectEdges.set(projectEdgeMap)
                apiProjectEdges.set(apiProjectEdgeMap)
                transitiveProjectEdges.set(transitiveProjectEdgeMap)
                externalDeps.set(externalDepMap)
            }
        }
    }

    private companion object {
        val MAIN_DEP_CONFIGS = setOf("api", "implementation", "compileOnly", "runtimeOnly")
    }
}
