plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.hchen.superlyric.network"
    compileSdk = 37

    defaultConfig {
        minSdk = 35
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    testOptions {
        unitTests.all {
            it.useJUnitPlatform()
        }
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    api(project(":features:superlyric:shared"))
    api(project(":features:superlyric:lyric-kernel"))
    implementation(libs.okhttp)
    implementation(libs.hooktool)
    implementation(libs.androidx.annotation)

    testImplementation(platform(libs.junit5.bom))
    testImplementation(libs.junit5.jupiter)
    testImplementation(libs.org.json)
    testRuntimeOnly(libs.junit5.platform.launcher)
}
