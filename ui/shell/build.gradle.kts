plugins {
    id("hyper.android.compose")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.hyper.enhanced.ui.shell"
}

dependencies {
    api(project(":core:design"))
    api(project(":data:api"))
    implementation(project(":core:contract"))
    implementation(project(":core:logging"))

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.activity.compose)

    implementation(libs.miuix.ui.android)
    implementation(libs.miuix.preference.android)
    implementation(libs.miuix.icons.symbol.android)
    implementation(libs.miuix.blur.android)
    implementation(libs.miuix.squircle.android)
    implementation(libs.miuix.nav.android)
    implementation(libs.miuix.glass.android)

    testImplementation(libs.junit)
}
