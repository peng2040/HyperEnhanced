pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        maven("https://jitpack.io")
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        if (file("third_party/local-maven").exists()) {
            maven {
                url = uri("third_party/local-maven")
                content {
                    includeModule("com.github.topjohnwu.libsu", "core")
                }
            }
        }
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}

rootProject.name = "HyperEnhanced"
include(":core-ics")
include(":core-root")
include(":core-hook")
include(":feature-calendar")
include(":feature-xiaoai")
include(":feature-reminder")
include(":feature-passkey")
include(":feature-superlyric:lyric-kernel")
include(":feature-superlyric:shared")
include(":feature-superlyric:hook-anchors")
include(":feature-superlyric:hooks-id")
include(":feature-superlyric:lyric-hook")
include(":feature-superlyric:lyric-network")
include(":feature-superlyric:lyric-service")
include(":feature-superlyric")
include(":feature-fanqie")
include(":app")
