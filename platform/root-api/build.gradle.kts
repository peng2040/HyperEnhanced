plugins {
    id("hyper.android.library")
}

android {
    namespace = "com.hyper.enhanced.platform.rootapi"
}

dependencies {
    implementation(project(":core:root"))
    api(project(":core:contract"))
    implementation(project(":core:logging"))
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
}
