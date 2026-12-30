plugins {
    id("hyper.android.library")
}

android {
    namespace = "com.hyper.enhanced.entry.xposed.publiconly"

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":core:contract"))
    implementation(project(":core:logging"))
    implementation(project(":core:hook-java"))
    implementation(project(":platform:hook-catalog"))

    // First-party system hooks ONLY (zero third-party apps, zero music players)
    implementation(project(":features:calendar:hook"))
    implementation(project(":features:xiaoai:hook"))
    implementation(project(":features:reminder:hook"))
    implementation(project(":features:intentresolver:hook"))
    implementation(project(":features:passkey"))
    implementation(project(":features:system-tweaks"))
    implementation(project(":features:systemui-icons"))
    implementation(project(":features:superlyric:system-plugin"))

    compileOnly(libs.libxposed.api)

    testImplementation(libs.junit)
    testImplementation(libs.libxposed.api)
}
