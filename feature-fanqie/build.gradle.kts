plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.hyper.enhanced.fanqie"
    compileSdk = 37

    defaultConfig {
        minSdk = 35
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

dependencies {
    compileOnly(libs.libxposed.api)
    implementation(libs.dexkit)
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
}
