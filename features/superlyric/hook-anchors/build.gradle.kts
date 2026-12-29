plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.hchen.superlyric.anchors"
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
    compileOnly(libs.libxposed.api)
    implementation(libs.hooktool)
    implementation(libs.dexkit)
    implementation(libs.dexkitcache)
    implementation(libs.androidx.annotation)

    testImplementation(platform(libs.junit5.bom))
    testImplementation(libs.junit5.jupiter)
    testRuntimeOnly(libs.junit5.platform.launcher)
}
