plugins {
    id("hyper.jvm.library")
}

dependencies {
    api(project(":data:api"))
    implementation(project(":core:contract"))
    implementation(project(":core:logging"))
    implementation(project(":core:ics"))
    api(libs.kotlinx.coroutines.core)
}
