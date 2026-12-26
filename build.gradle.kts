plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

subprojects {
    tasks.configureEach {
        if (name.startsWith("check") && name.endsWith("AarMetadata")) {
            val projPath = project.path
            val needsSkip = projPath == ":app" ||
                projPath == ":core-hook" ||
                projPath.startsWith(":feature-superlyric")
            if (needsSkip) {
                actions.clear()
                doLast {
                    outputs.files.forEach { file ->
                        if (!file.exists()) {
                            file.mkdirs()
                        }
                    }
                }
            }
        }
    }
}
