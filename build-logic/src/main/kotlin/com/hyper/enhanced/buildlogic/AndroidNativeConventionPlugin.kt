package com.hyper.enhanced.buildlogic

import com.android.build.api.dsl.LibraryExtension
import java.io.File
import java.io.StringReader
import java.util.Properties
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

class AndroidNativeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.android.library")

            val localPropsFile = rootProject.layout.projectDirectory.file("local.properties")
            val localPropsContent = providers.fileContents(localPropsFile).asText.orNull
            val localProps = Properties().apply {
                if (!localPropsContent.isNullOrEmpty()) {
                    StringReader(localPropsContent).use { load(it) }
                }
            }
            val sdkDirPath = localProps.getProperty("sdk.dir")
                ?: providers.environmentVariable("ANDROID_SDK_ROOT").orNull
                ?: providers.environmentVariable("ANDROID_HOME").orNull
            val hasSdkNdk = sdkDirPath != null &&
                File(sdkDirPath, "ndk").let { it.exists() && (it.listFiles()?.isNotEmpty() == true) }
            val androidNdkHome = providers.environmentVariable("ANDROID_NDK_HOME").orNull

            extensions.configure<LibraryExtension> {
                compileSdk = 37
                ndkVersion = DEFAULT_NDK_VERSION

                if (androidNdkHome.isNullOrBlank() && !hasSdkNdk) {
                    val fallbackNdk = File(FALLBACK_NDK_PATH)
                    if (fallbackNdk.exists()) {
                        ndkPath = fallbackNdk.absolutePath
                    }
                }

                defaultConfig {
                    minSdk = 35
                    val consumerRules = file("consumer-rules.pro")
                    if (consumerRules.exists()) {
                        consumerProguardFiles(consumerRules)
                    }
                    ndk {
                        abiFilters += "arm64-v8a"
                    }
                    externalNativeBuild {
                        cmake {
                            arguments += "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON"
                        }
                    }
                }

                externalNativeBuild {
                    cmake {
                        version = DEFAULT_CMAKE_VERSION
                        val cmakeFile = file("src/main/cpp/CMakeLists.txt")
                        if (cmakeFile.exists()) {
                            path = cmakeFile
                        }
                    }
                }

                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_21
                    targetCompatibility = JavaVersion.VERSION_21
                }
            }

            extensions.findByType(KotlinAndroidProjectExtension::class.java)?.apply {
                compilerOptions {
                    jvmTarget.set(JvmTarget.JVM_21)
                }
            }
        }
    }

    private companion object {
        const val DEFAULT_NDK_VERSION = "27.2.12479018"
        const val FALLBACK_NDK_PATH = "D:/Libs/android-sdk/ndk/27.2.12479018"
        const val DEFAULT_CMAKE_VERSION = "3.22.1"
    }
}
