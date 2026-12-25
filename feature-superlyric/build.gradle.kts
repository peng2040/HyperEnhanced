plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.hyper.enhanced.superlyric"
    compileSdk = 36

    defaultConfig {
        minSdk = 34
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    api(project(":feature-superlyric:lyric-kernel"))
    api(project(":feature-superlyric:shared"))
    api(project(":feature-superlyric:hook-anchors"))
    api(project(":feature-superlyric:hooks-id"))
    api(project(":feature-superlyric:lyric-hook"))
    api(project(":feature-superlyric:lyric-network"))
    api(project(":feature-superlyric:lyric-service"))

    api(libs.superlyricapi)
    implementation(libs.hooktool)
    compileOnly(libs.libxposed.api)
    implementation(libs.androidx.annotation)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
}
