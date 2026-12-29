plugins {
    id("hyper.android.library")
}

android {
    namespace = "com.hyper.enhanced.xiaoai.hook"

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":core:hook-java"))
    compileOnly(libs.libxposed.api)
    implementation(libs.dexkit)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(libs.libxposed.api)
}
