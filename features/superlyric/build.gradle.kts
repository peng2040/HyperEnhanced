plugins {
    id("hyper.android.library")
}

android {
    namespace = "com.hyper.enhanced.superlyric"

    buildFeatures {
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":core:hook-java"))

    // All 7 upstream submodules encapsulated as implementation (no api leak outside :features:superlyric)
    implementation(project(":features:superlyric:lyric-kernel"))
    implementation(project(":features:superlyric:shared"))
    implementation(project(":features:superlyric:hook-anchors"))
    implementation(project(":features:superlyric:hooks-id"))
    implementation(project(":features:superlyric:lyric-hook"))
    implementation(project(":features:superlyric:lyric-network"))
    implementation(project(":features:superlyric:lyric-service"))

    implementation(libs.superlyricapi)
    implementation(libs.hooktool)
    compileOnly(libs.libxposed.api)
    implementation(libs.androidx.annotation)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(libs.libxposed.api)
}
