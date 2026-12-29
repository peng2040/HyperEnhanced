plugins {
    id("hyper.android.library")
}

android {
    namespace = "com.hyper.enhanced.bilibili"

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":core:hook-java"))
    implementation(project(":core:contract"))
    implementation(project(":core:logging"))
    compileOnly(libs.libxposed.api)
    implementation(libs.dexkit)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(libs.libxposed.api)
}
