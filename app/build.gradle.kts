import java.util.Properties
import org.gradle.api.GradleException

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val publicKeystorePropsFile = rootProject.file("keystore.properties")
val publicKeystoreProps = Properties().apply {
    if (publicKeystorePropsFile.exists()) {
        publicKeystorePropsFile.inputStream().use { load(it) }
    }
}
val publicStorePath = System.getenv("HYPER_KEYSTORE_PATH")
    ?: publicKeystoreProps.getProperty("storeFile")
val publicStorePassword = System.getenv("HYPER_KEYSTORE_PASSWORD")
    ?: publicKeystoreProps.getProperty("storePassword")
val publicKeyAlias = System.getenv("HYPER_KEYSTORE_ALIAS")
    ?: publicKeystoreProps.getProperty("keyAlias")
val publicKeyPassword = System.getenv("HYPER_KEY_PASSWORD")
    ?: publicKeystoreProps.getProperty("keyPassword")

val publicStoreFile = publicStorePath?.takeIf { it.isNotBlank() }?.let { file(it) }
val hasPublicKeystore = publicStoreFile != null &&
    publicStoreFile.exists() &&
    !publicStorePassword.isNullOrBlank() &&
    !publicKeyAlias.isNullOrBlank() &&
    !publicKeyPassword.isNullOrBlank()

android {
    namespace = "com.hyper.enhanced"
    compileSdk = 36

    val localProps = Properties().apply {
        val f = rootProject.file("local.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    val sdkDirPath = localProps.getProperty("sdk.dir") ?: System.getenv("ANDROID_SDK_ROOT") ?: System.getenv("ANDROID_HOME")
    val hasSdkNdk = sdkDirPath != null && File(sdkDirPath, "ndk").exists() && (File(sdkDirPath, "ndk").listFiles()?.isNotEmpty() == true)
    if (System.getenv("ANDROID_NDK_HOME").isNullOrBlank() && !hasSdkNdk) {
        val fallbackNdk = File("D:/Libs/android-sdk/ndk/27.2.12479018")
        if (fallbackNdk.exists()) {
            ndkVersion = "27.2.12479018"
            ndkPath = fallbackNdk.absolutePath
        }
    }

    defaultConfig {
        applicationId = "com.hyper.enhanced"
        minSdk = 34
        targetSdk = 36
        versionCode = 5
        versionName = "1.1.0-RC1"
        ndk {
            abiFilters += "arm64-v8a"
        }
        externalNativeBuild {
            cmake {
                arguments += "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON"
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    if (hasPublicKeystore) {
        signingConfigs {
            create("publicRelease") {
                storeFile = publicStoreFile
                storePassword = publicStorePassword
                keyAlias = publicKeyAlias
                keyPassword = publicKeyPassword
            }
        }
    }

    buildTypes {
        getByName("debug") {
            buildConfigField("String", "BUILD_CHANNEL", "\"debug\"")
            buildConfigField("boolean", "IS_PRIVATE_BUILD", "true")
        }
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Internal baseline template; use privateStable / publicStable for actual distribution
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("String", "BUILD_CHANNEL", "\"release\"")
            buildConfigField("boolean", "IS_PRIVATE_BUILD", "false")
        }
        create("privateStable") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("String", "BUILD_CHANNEL", "\"private\"")
            buildConfigField("boolean", "IS_PRIVATE_BUILD", "true")
        }
        create("publicStable") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            signingConfig = if (hasPublicKeystore) signingConfigs.getByName("publicRelease") else null
            buildConfigField("String", "BUILD_CHANNEL", "\"public\"")
            buildConfigField("boolean", "IS_PRIVATE_BUILD", "false")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        prefab = true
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
    implementation(project(":feature-superlyric"))
    implementation(project(":feature-fanqie"))

    compileOnly(libs.libxposed.api)
    implementation(libs.libxposed.service)
    implementation(libs.shadowhook)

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
    implementation(libs.miuix.glass.android)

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

val verifyPublicSigningConfigured = tasks.register("verifyPublicSigningConfigured") {
    doFirst {
        if (!hasPublicKeystore) {
            throw GradleException(
                "未配置 Public Stable 独立签名私钥！请参考 keystore.properties.example 创建 keystore.properties，" +
                    "或设置环境变量 HYPER_KEYSTORE_PATH / HYPER_KEYSTORE_PASSWORD / HYPER_KEYSTORE_ALIAS / HYPER_KEY_PASSWORD。"
            )
        }
    }
}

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

val copyPrivateStableApkToApks = tasks.register<Copy>("copyPrivateStableApkToApks") {
    from(layout.buildDirectory.dir("outputs/apk/privateStable")) {
        include("*.apk")
    }
    into(apksOutputDir)
    rename { "HyperEnhanced-private-stable.apk" }
}

val copyPublicStableApkToApks = tasks.register<Copy>("copyPublicStableApkToApks") {
    from(layout.buildDirectory.dir("outputs/apk/publicStable")) {
        include("*.apk")
    }
    into(apksOutputDir)
    rename { "HyperEnhanced-public-stable.apk" }
}

tasks.configureEach {
    if (name == "assembleDebug") {
        finalizedBy(copyDebugApkToApks)
    }
    if (name == "assembleRelease") {
        finalizedBy(copyReleaseApkToApks)
    }
    if (name == "assemblePrivateStable") {
        finalizedBy(copyPrivateStableApkToApks)
    }
    if (name == "assemblePublicStable") {
        dependsOn(verifyPublicSigningConfigured)
        finalizedBy(copyPublicStableApkToApks)
    }
    if (name == "packagePublicStable") {
        dependsOn(verifyPublicSigningConfigured)
    }
}
