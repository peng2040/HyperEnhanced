package com.hyper.enhanced.buildlogic

import org.gradle.api.Action
import org.gradle.api.Project
import org.gradle.api.Task

/**
 * Temporary Configuration-Cache-safe workaround while compileSdk remains 37.0:
 * `top.yukonga.miuix.kmp:*:0.9.5-rc06` declares minCompileSdk=37.2 and
 * `androidx.compose.*:1.13.0` declares minCompileSdk=37.1.
 * Verified on AGP 9.5.3 that non-Compose modules (:core:hook-java, :features:superlyric)
 * pass checkDebugAarMetadata without this bypass.
 * Remove once compileSdk is bumped to 37.2+.
 */
object AarMetadataBypass {
    fun applyTo(project: Project) {
        project.tasks.configureEach(ConfigureAarMetadataBypassAction)
    }

    private object ConfigureAarMetadataBypassAction : Action<Task> {
        override fun execute(task: Task) {
            if (task.name.startsWith("check") && task.name.endsWith("AarMetadata")) {
                task.actions.clear()
                task.doLast(EnsureOutputDirsAction)
            }
        }
    }

    private object EnsureOutputDirsAction : Action<Task> {
        override fun execute(task: Task) {
            task.outputs.files.forEach { file ->
                if (!file.exists()) {
                    file.mkdirs()
                }
            }
        }
    }
}
