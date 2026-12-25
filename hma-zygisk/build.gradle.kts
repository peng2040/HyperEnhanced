import com.android.build.api.dsl.ApkSigningConfig
import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.CommonExtension
import com.android.build.api.dsl.LibraryExtension
import java.util.Properties

plugins {
    alias(libs.plugins.kotlin) apply false
    alias(libs.plugins.agp.app) apply false
    alias(libs.plugins.agp.lib) apply false
    alias(libs.plugins.nav.safeargs.kotlin) apply false
    alias(libs.plugins.com.github.aerathstuff.zygoteloader) apply false
}

val minSdkVer = 29
extra["minSdkVer"] = minSdkVer
val targetSdkVer = 37
extra["targetSdkVer"] = targetSdkVer
val minorSdkVer = 2
extra["minorSdkVer"] = minorSdkVer

val appVerCode = 1
extra["appVerCode"] = appVerCode
val appVerName = "1.0.0-hma"
extra["appVerName"] = appVerName

val configVerCode = 95
extra["configVerCode"] = configVerCode

val minBackupVerCode = 65
extra["minBackupVerCode"] = minBackupVerCode

val appPackageName = "com.hyper.enhanced"
extra["appPackageName"] = appPackageName

extra["localBuild"] = false
extra["officialBuild"] = false

val androidSourceCompatibility = JavaVersion.VERSION_21
val androidTargetCompatibility = JavaVersion.VERSION_21

tasks.register("clean", Delete::class) {
    description = "Clean the build directory"
    delete(rootProject.layout.buildDirectory)
}

fun Project.createProvidedSigningConfig(android: CommonExtension): ApkSigningConfig? {
    val propsFile = rootProject.file("../keystore.properties")
    val props = Properties().apply {
        if (propsFile.exists()) {
            propsFile.inputStream().use { load(it) }
        }
    }
    val storePath = System.getenv("HYPER_KEYSTORE_PATH") ?: props.getProperty("storeFile")
    val storePassword = System.getenv("HYPER_KEYSTORE_PASSWORD") ?: props.getProperty("storePassword")
    val keyAlias = System.getenv("HYPER_KEYSTORE_ALIAS") ?: props.getProperty("keyAlias")
    val keyPassword = System.getenv("HYPER_KEY_PASSWORD") ?: props.getProperty("keyPassword")

    val storeFileObj = storePath?.takeIf { it.isNotBlank() }?.let { rootProject.file("../$it").takeIf { f -> f.exists() } ?: file(it) }
    if (storeFileObj == null || !storeFileObj.exists() ||
        storePassword.isNullOrBlank() || keyAlias.isNullOrBlank() || keyPassword.isNullOrBlank()
    ) {
        return null
    }

    logger.lifecycle("Using provided HyperEnhanced signing key for HMA Zygisk module")

    return android.signingConfigs.create("config").apply {
        storeFile = storeFileObj
        this.storePassword = storePassword
        this.keyAlias = keyAlias
        this.keyPassword = keyPassword
    }
}

private fun CommonExtension.applySharedAndroidConfig() {
    compileSdk {
        version = release(targetSdkVer) {
            minorApiLevel = minorSdkVer
        }
    }

    compileOptions.sourceCompatibility = androidSourceCompatibility
    compileOptions.targetCompatibility = androidTargetCompatibility
}

fun Project.configureBaseExtension() {
    extensions.findByType<ApplicationExtension>()?.run {
        applySharedAndroidConfig()

        defaultConfig {
            minSdk = minSdkVer
            targetSdk = targetSdkVer
            versionCode = appVerCode
            versionName = appVerName
        }

        val providedSigningConfig = createProvidedSigningConfig(this)

        buildTypes {
            all {
                signingConfig = providedSigningConfig ?: signingConfigs.getByName("debug")
            }
            named("release") {
                isMinifyEnabled = true
                isShrinkResources = true
                proguardFiles(
                    getDefaultProguardFile("proguard-android-optimize.txt"),
                    "proguard-rules.pro",
                )
            }
        }

        dependenciesInfo {
            includeInApk = false
            includeInBundle = false
        }
    }

    extensions.findByType<LibraryExtension>()?.run {
        applySharedAndroidConfig()

        defaultConfig {
            minSdk = minSdkVer
            consumerProguardFiles("proguard-rules.pro")
        }

        val providedSigningConfig = createProvidedSigningConfig(this)

        buildTypes {
            all {
                signingConfig = providedSigningConfig ?: signingConfigs.getByName("debug")
            }
            named("release") {
                isMinifyEnabled = true
                proguardFiles(
                    getDefaultProguardFile("proguard-android-optimize.txt"),
                    "proguard-rules.pro",
                )
            }
        }
    }
}

subprojects {
    plugins.withId("com.android.application") {
        configureBaseExtension()
    }
    plugins.withId("com.android.library") {
        configureBaseExtension()
    }
}
