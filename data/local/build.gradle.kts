plugins {
    id("hyper.android.library")
}

android {
    namespace = "com.hyper.enhanced.data.local"

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

dependencies {
    api(project(":data:api"))
    implementation(project(":core:contract"))
    implementation(project(":core:logging"))
    implementation(project(":core:ics"))
    implementation(libs.superlyricapi)
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
