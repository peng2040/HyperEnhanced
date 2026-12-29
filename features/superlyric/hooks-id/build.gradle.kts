plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.hchen.superlyric.identity"
    compileSdk = 37

    defaultConfig {
        minSdk = 35
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        buildConfig = true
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
    implementation(project(":features:superlyric:hook-anchors"))
    implementation(libs.hooktool)
    implementation(libs.androidx.annotation)

    testImplementation(platform(libs.junit5.bom))
    testImplementation(libs.junit5.jupiter)
    testRuntimeOnly(libs.junit5.platform.launcher)
}
