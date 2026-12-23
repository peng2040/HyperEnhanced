plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.hyper.enhanced"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.hyper.enhanced"
        minSdk = 34
        targetSdk = 36
        versionCode = 4
        versionName = "1.1.0-beta.1"
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Sign with debug key when no custom release keystore is provided so APK is directly installable
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(project(":core-ics"))
    implementation(project(":core-root"))
    implementation(project(":core-hook"))
    implementation(project(":feature-calendar"))
    implementation(project(":feature-xiaoai"))
    implementation(project(":feature-reminder"))
    implementation(project(":feature-passkey"))

    compileOnly(libs.libxposed.api)
    implementation(libs.libxposed.service)
    implementation(libs.libsu.core)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(libs.miuix.ui.android)
    implementation(libs.miuix.preference.android)
    implementation(libs.miuix.icons.symbol.android)
    implementation(libs.miuix.blur.android)
    implementation(libs.miuix.squircle.android)
    implementation(libs.miuix.nav.android)
    implementation(libs.miuix.material)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.configureEach {
    if (name.startsWith("check") && name.endsWith("AarMetadata")) {
        enabled = false
    }
}

val apksOutputDir = rootProject.layout.projectDirectory.dir("APKS")

val copyDebugApkToApks = tasks.register<Copy>("copyDebugApkToApks") {
    from(layout.buildDirectory.dir("outputs/apk/debug")) {
        include("*.apk")
    }
    into(apksOutputDir)
    rename { "HyperEnhanced-debug.apk" }
}

val copyReleaseApkToApks = tasks.register<Copy>("copyReleaseApkToApks") {
    from(layout.buildDirectory.dir("outputs/apk/release")) {
        include("*.apk")
    }
    into(apksOutputDir)
    rename { "HyperEnhanced-release.apk" }
}

tasks.configureEach {
    if (name == "assembleDebug") {
        finalizedBy(copyDebugApkToApks)
    }
    if (name == "assembleRelease") {
        finalizedBy(copyReleaseApkToApks)
    }
}
