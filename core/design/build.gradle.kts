plugins {
    id("hyper.android.compose")
}

android {
    namespace = "com.hyper.enhanced.design"
}

dependencies {
    api(project(":core:contract"))
    implementation(project(":core:logging"))

    implementation(libs.miuix.ui.android)
    implementation(libs.miuix.preference.android)
    implementation(libs.miuix.icons.symbol.android)
    implementation(libs.miuix.blur.android)
    implementation(libs.miuix.squircle.android)
    implementation(libs.miuix.nav.android)
    implementation(libs.miuix.glass.android)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)

    testImplementation(libs.junit)
}
