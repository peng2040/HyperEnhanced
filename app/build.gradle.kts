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
    compileSdk = 37

    defaultConfig {
        applicationId = "com.hyper.enhanced"
        minSdk = 35
        targetSdk = 37
        versionCode = 5
        versionName = "1.1.4-rc1"
        ndk {
            abiFilters += "arm64-v8a"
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

    val preferredSigningConfig = if (hasPublicKeystore) {
        signingConfigs.getByName("publicRelease")
    } else {
        signingConfigs.getByName("debug")
    }

    buildTypes {
        getByName("debug") {
            signingConfig = preferredSigningConfig
            buildConfigField("String", "BUILD_CHANNEL", "\"debug\"")
            buildConfigField("boolean", "IS_PRIVATE_BUILD", "true")
            buildConfigField("boolean", "IS_FIRST_PARTY_ONLY", "false")
        }
        getByName("release") {
            // Internal R8 base inherited by privateStable & publicStable (variant disabled below)
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = preferredSigningConfig
            buildConfigField("String", "BUILD_CHANNEL", "\"public\"")
            buildConfigField("boolean", "IS_PRIVATE_BUILD", "false")
            buildConfigField("boolean", "IS_FIRST_PARTY_ONLY", "true")
        }
        create("privateStable") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            signingConfig = preferredSigningConfig
            buildConfigField("String", "BUILD_CHANNEL", "\"private\"")
            buildConfigField("boolean", "IS_PRIVATE_BUILD", "true")
            buildConfigField("boolean", "IS_FIRST_PARTY_ONLY", "false")
        }
        create("publicStable") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            signingConfig = if (hasPublicKeystore) signingConfigs.getByName("publicRelease") else null
            buildConfigField("String", "BUILD_CHANNEL", "\"public\"")
            buildConfigField("boolean", "IS_PRIVATE_BUILD", "false")
            buildConfigField("boolean", "IS_FIRST_PARTY_ONLY", "true")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    // Disable standalone `release` variant: release builds are strictly `privateStable` and `publicStable`.
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

androidComponents {
    beforeVariants(selector().withBuildType("release")) { variantBuilder ->
        variantBuilder.enable = false
    }
    onVariants(selector().withBuildType("publicStable")) { variant ->
        variant.applicationId.set("io.github.peng2040.hyperenhanced")
    }
}

dependencies {
    // L0
    implementation(project(":core:contract"))
    implementation(project(":core:logging"))
    implementation(project(":core:ics"))
    implementation(project(":core:design"))
    implementation(project(":core:root"))
    implementation(project(":native-runtime"))

    // L1
    implementation(project(":platform:root-api"))
    implementation(project(":platform:hook-catalog"))
    implementation(project(":platform:diagnostics"))

    // L2-lower (Data: local only, never :data:template)
    implementation(project(":data:api"))
    implementation(project(":data:local"))

    // L2-upper (UI track)
    implementation(project(":ui:shell"))
    implementation(project(":ui:debug"))

    // L2-upper (Business Domain track)
    implementation(project(":features:calendar:domain"))
    implementation(project(":features:xiaoai:domain"))
    implementation(project(":features:xiaoai:mcp"))
    implementation(project(":features:reminder:domain"))
    implementation(project(":features:intentresolver:domain"))

    // L3 (Xposed entry assembler: full bundle for debug/privateStable, first-party-only for publicStable)
    "debugImplementation"(project(":entry-xposed"))
    "privateStableImplementation"(project(":entry-xposed"))
    "publicStableImplementation"(project(":entry-xposed-public"))

    // Xposed service binding (App process -> LSPosed service)
    compileOnly(libs.libxposed.api)
    implementation(libs.libxposed.service)

    // Coroutines & JSON
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    // Minimal Compose & Activity wiring for thin shell Activities
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.miuix.ui.android)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.miuix.nav.android)
    testImplementation(libs.libxposed.api)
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
