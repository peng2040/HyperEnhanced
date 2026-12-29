plugins {
    id("hyper.android.library")
}

android {
    namespace = "com.hyper.enhanced.root"
}

dependencies {
    api(project(":core:contract"))
    implementation(project(":core:logging"))
    implementation(libs.libsu.core)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}
