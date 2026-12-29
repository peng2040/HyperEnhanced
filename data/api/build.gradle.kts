plugins {
    id("hyper.jvm.library")
}

dependencies {
    api(project(":core:contract"))
    api(project(":core:logging"))
    api(project(":core:ics"))
    api(libs.kotlinx.coroutines.core)
    implementation(libs.org.json)
}
