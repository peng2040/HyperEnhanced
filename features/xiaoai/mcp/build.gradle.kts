plugins {
    id("hyper.android.library")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.hyper.enhanced.xiaoai.mcp"
}

dependencies {
    implementation(project(":core:contract"))
    implementation(project(":core:logging"))
    implementation(project(":features:xiaoai:domain"))
    implementation(libs.mcp.kotlin.sdk.server)
    implementation(libs.ktor.server.cio)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.auth)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.okhttp)
    testImplementation(libs.kotlinx.coroutines.test)
}
