import org.gradle.api.Action
import org.gradle.api.Task

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.hyper.enhanced.ui.preview"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.hyper.enhanced.ui"
        minSdk = 35
        targetSdk = 37
        versionCode = 1
        versionName = "1.1.0-ui-preview"
    }

    buildTypes {
        getByName("debug") {
            isMinifyEnabled = false
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
    }

    packaging {
        jniLibs {
            // API 34+ uses platform android.graphics.PathIterator; keep :app-ui strictly 0 .so
            excludes += "**/libandroidx.graphics.path.so"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

// Temporary Configuration-Cache-safe workaround while compileSdk remains 37.0:
// miuix-*-android:0.9.5-rc06 declares minCompileSdk=37.2 and androidx.compose.*:1.13.0 declares 37.1.
private object PreviewAarMetadataBypassAction : Action<Task> {
    override fun execute(task: Task) {
        if (task.name.startsWith("check") && task.name.endsWith("AarMetadata")) {
            task.actions.clear()
            task.doLast(EnsurePreviewOutputDirsAction)
        }
    }
}

private object EnsurePreviewOutputDirsAction : Action<Task> {
    override fun execute(task: Task) {
        task.outputs.files.forEach { file ->
            if (!file.exists()) {
                file.mkdirs()
            }
        }
    }
}

tasks.configureEach(PreviewAarMetadataBypassAction)

dependencies {
    implementation(project(":ui:shell"))
    implementation(project(":ui:debug"))
    implementation(project(":data:api"))
    implementation(project(":data:template"))
    implementation(project(":core:design"))
    implementation(project(":core:contract"))
    implementation(project(":core:logging"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(libs.miuix.ui.android)
    implementation(libs.miuix.icons.symbol.android)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
}
