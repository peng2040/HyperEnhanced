plugins {
    id("hyper.android.library")
}

android {
    namespace = "com.hyper.enhanced.entry.xposed"

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":core:contract"))
    implementation(project(":core:logging"))
    implementation(project(":core:hook-java"))
    implementation(project(":platform:hook-catalog"))

    implementation(project(":features:calendar:hook"))
    implementation(project(":features:xiaoai:hook"))
    implementation(project(":features:reminder:hook"))
    implementation(project(":features:intentresolver:hook"))
    implementation(project(":features:passkey"))
    implementation(project(":features:fanqie"))
    implementation(project(":features:coolapk"))
    implementation(project(":features:bilibili"))
    implementation(project(":features:system-tweaks"))
    implementation(project(":features:systemui-icons"))
    implementation(project(":features:superlyric"))

    compileOnly(libs.libxposed.api)

    testImplementation(libs.junit)
    testImplementation(libs.libxposed.api)
}
