plugins {
    id("hyper.android.compose")
}

android {
    namespace = "com.hyper.enhanced.ui.debug"
}

dependencies {
    api(project(":core:design"))
    api(project(":data:api"))
    implementation(project(":core:contract"))
    implementation(project(":core:logging"))

    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.activity.compose)

    implementation(libs.miuix.ui.android)
    implementation(libs.miuix.preference.android)
    implementation(libs.miuix.icons.symbol.android)
    implementation(libs.miuix.squircle.android)

    testImplementation(libs.junit)
}
