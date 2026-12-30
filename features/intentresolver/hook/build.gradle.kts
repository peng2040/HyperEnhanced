plugins {
    id("hyper.android.library")
}

android {
    namespace = "com.hyper.enhanced.intentresolver.hook"

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":core:contract"))
    implementation(project(":core:logging"))
    implementation(project(":core:hook-java"))
    compileOnly(libs.libxposed.api)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(libs.libxposed.api)
}
