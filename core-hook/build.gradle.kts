plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.hyper.enhanced.hook"
    compileSdk = 36

    defaultConfig {
        minSdk = 34
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

dependencies {
    compileOnly(libs.libxposed.api)
    implementation(project(":feature-passkey"))
    implementation(project(":feature-superlyric"))
    implementation(project(":feature-fanqie"))
    implementation(project(":feature-xiaoai"))
    implementation(libs.dexkit)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}
