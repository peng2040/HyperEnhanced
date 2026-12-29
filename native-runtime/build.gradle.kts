plugins {
    id("hyper.android.native")
}

android {
    namespace = "com.hyper.enhanced.native_runtime"

    buildFeatures {
        prefab = true
    }

    packaging {
        jniLibs {
            // Avoid duplicating libshadowhook.so already provided by the shadowhook AAR
            excludes += "**/libshadowhook.so"
        }
    }
}

dependencies {
    implementation(libs.shadowhook)
}
