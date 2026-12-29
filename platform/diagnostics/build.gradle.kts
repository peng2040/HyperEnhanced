plugins {
    id("hyper.android.library")
}

android {
    namespace = "com.hyper.enhanced.platform.diagnostics"
}

dependencies {
    implementation(project(":core:root"))
    api(project(":core:contract"))
    api(project(":core:logging"))
    implementation(project(":platform:hook-catalog"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}
