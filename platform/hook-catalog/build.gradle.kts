plugins {
    id("hyper.android.library")
}

android {
    namespace = "com.hyper.enhanced.platform.hookcatalog"
}

dependencies {
    api(project(":core:hook-java"))
    api(project(":core:contract"))
    implementation(project(":core:logging"))
    compileOnly(libs.libxposed.api)
    testImplementation(libs.junit)
    testImplementation(libs.libxposed.api)
}
