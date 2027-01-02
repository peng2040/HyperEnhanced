import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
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
    namespace = "com.hyper.enhanced.ui.preview"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.hyper.enhanced.ui"
        minSdk = 35
        targetSdk = 37
        versionCode = 1
        versionName = "1.1.0-ui-preview"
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
            isMinifyEnabled = false
            signingConfig = preferredSigningConfig
        }
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = preferredSigningConfig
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

// check*AarMetadata bypass while compileSdk remains 37.0 is applied centrally
// via build-logic's AarMetadataBypass in DependencyGuardPlugin (remove once compileSdk is 37.2+).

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
