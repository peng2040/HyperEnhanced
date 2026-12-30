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

// L0: Core contracts, logging, and 5 isolated capability bases
include(":core:contract")
include(":core:logging")
include(":core:ics")
include(":core:design")
include(":core:root")
include(":core:hook-java")
include(":native-runtime")

// L1: Platform facades & registries
include(":platform:root-api")
include(":platform:hook-catalog")
include(":platform:diagnostics")

// L2-lower: Data domain (pure contract, Android local, pure JVM template)
include(":data:api")
include(":data:local")
include(":data:template")

// L2-upper (UI track): Pure Compose UI shell & dual-mode debug drawer
include(":ui:shell")
include(":ui:debug")

// L2-upper (Business Domain track): Main-process domain logic (via :platform:root-api)
include(":features:calendar:domain")
include(":features:xiaoai:domain")
include(":features:xiaoai:mcp")
include(":features:reminder:domain")
include(":features:intentresolver:domain")

// L2-upper (Business Hook track): Host-process Xposed hook plugins (via :core:hook-java)
include(":features:calendar:hook")
include(":features:xiaoai:hook")
include(":features:reminder:hook")
include(":features:intentresolver:hook")
include(":features:passkey")
include(":features:fanqie")
include(":features:coolapk")
include(":features:bilibili")
include(":features:system-tweaks")
include(":features:systemui-icons")
include(":features:superlyric:lyric-kernel")
include(":features:superlyric:shared")
include(":features:superlyric:hook-anchors")
include(":features:superlyric:hooks-id")
include(":features:superlyric:lyric-hook")
include(":features:superlyric:lyric-network")
include(":features:superlyric:lyric-service")
include(":features:superlyric:system-plugin")
include(":features:superlyric")

// L3: Xposed entry assemblers
include(":entry-xposed")
include(":entry-xposed-public")

// L4: Dual thin application shells
include(":app")
include(":app-ui")
