plugins {
    id("hyper.android.library")
}

android {
    namespace = "com.hyper.enhanced.superlyric.systemonly"

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":core:hook-java"))
    implementation(project(":features:superlyric:lyric-service"))

    implementation(libs.superlyricapi)
    implementation(libs.hooktool)
    compileOnly(libs.libxposed.api)
    implementation(libs.androidx.annotation)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(libs.libxposed.api)
}
