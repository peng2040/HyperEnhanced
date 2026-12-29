plugins {
    `kotlin-dsl`
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

dependencies {
    implementation("com.android.tools.build:gradle:${libs.versions.agp.get()}")
    implementation("org.jetbrains.kotlin:kotlin-gradle-plugin:${libs.versions.kotlin.get()}")
    implementation("org.jetbrains.kotlin:compose-compiler-gradle-plugin:${libs.versions.kotlin.get()}")
}

gradlePlugin {
    plugins {
        register("hyperJvmLibrary") {
            id = "hyper.jvm.library"
            implementationClass = "com.hyper.enhanced.buildlogic.JvmLibraryConventionPlugin"
        }
        register("hyperAndroidLibrary") {
            id = "hyper.android.library"
            implementationClass = "com.hyper.enhanced.buildlogic.AndroidLibraryConventionPlugin"
        }
        register("hyperAndroidCompose") {
            id = "hyper.android.compose"
            implementationClass = "com.hyper.enhanced.buildlogic.AndroidComposeConventionPlugin"
        }
        register("hyperAndroidNative") {
            id = "hyper.android.native"
            implementationClass = "com.hyper.enhanced.buildlogic.AndroidNativeConventionPlugin"
        }
        register("hyperDependencyGuard") {
            id = "hyper.dependency.guard"
            implementationClass = "com.hyper.enhanced.buildlogic.DependencyGuardPlugin"
        }
    }
}
