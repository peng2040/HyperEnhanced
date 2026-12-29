plugins {
    id("hyper.android.library")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.hyper.enhanced.calendar"
}

dependencies {
    implementation(project(":core:contract"))
    implementation(project(":core:logging"))
    implementation(project(":core:ics"))
    implementation(project(":platform:root-api"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
