// SPDX-License-Identifier: GPL-3.0-or-later
import java.io.File
import java.util.Properties
import org.gradle.api.GradleException
import org.gradle.api.tasks.Exec
import org.gradle.api.tasks.bundling.Zip

plugins {
    base
}

val moduleId = "he_systemless_api"
val moduleVersion = "1.2.0-RC1"
val moduleVersionCode = 6
val targetAbi = "arm64-v8a"
val androidPlatform = "android-35"
val defaultNdkVersion = "27.2.12479018"
val defaultCmakeVersion = "3.22.1"
val fallbackNdkPath = "D:/Libs/android-sdk/ndk/$defaultNdkVersion"

fun loadPropertiesIfExists(file: File): Properties = Properties().apply {
    if (file.isFile) {
        file.inputStream().use { load(it) }
    }
}

val parentLocalProps = loadPropertiesIfExists(file("../local.properties"))
val selfLocalProps = loadPropertiesIfExists(file("local.properties"))

fun resolveSdkDir(): File {
    val candidates = listOfNotNull(
        parentLocalProps.getProperty("sdk.dir"),
        selfLocalProps.getProperty("sdk.dir"),
        System.getenv("ANDROID_SDK_ROOT"),
        System.getenv("ANDROID_HOME")
    ).map { File(it) }
    return candidates.firstOrNull { it.isDirectory }
        ?: throw GradleException(
            "Unable to locate Android SDK directory. Set sdk.dir in ../local.properties or ANDROID_SDK_ROOT."
        )
}

fun resolveNdkDir(sdkDir: File): File {
    val envNdk = System.getenv("ANDROID_NDK_HOME")?.takeIf { it.isNotBlank() }?.let { File(it) }
    val candidates = buildList {
        if (envNdk != null) add(envNdk)
        parentLocalProps.getProperty("ndk.dir")?.takeIf { it.isNotBlank() }?.let { add(File(it)) }
        selfLocalProps.getProperty("ndk.dir")?.takeIf { it.isNotBlank() }?.let { add(File(it)) }
        add(File(sdkDir, "ndk/$defaultNdkVersion"))
        System.getenv("ANDROID_SDK_ROOT")?.takeIf { it.isNotBlank() }
            ?.let { add(File(it, "ndk/$defaultNdkVersion")) }
        System.getenv("ANDROID_HOME")?.takeIf { it.isNotBlank() }
            ?.let { add(File(it, "ndk/$defaultNdkVersion")) }
        add(File(fallbackNdkPath))
        File(sdkDir, "ndk").listFiles()?.filter { it.isDirectory }?.sortedDescending()?.forEach { add(it) }
    }
    return candidates.firstOrNull {
        File(it, "build/cmake/android.toolchain.cmake").isFile
    } ?: throw GradleException(
        "Unable to locate Android NDK ($defaultNdkVersion). Checked sdk.dir/ndk, ANDROID_NDK_HOME, and $fallbackNdkPath."
    )
}

fun resolveCmakeBinDir(sdkDir: File): File {
    val exeSuffix = if (System.getProperty("os.name").lowercase().contains("win")) ".exe" else ""
    val candidates = buildList {
        add(File(sdkDir, "cmake/$defaultCmakeVersion/bin"))
        System.getenv("ANDROID_SDK_ROOT")?.takeIf { it.isNotBlank() }
            ?.let { add(File(it, "cmake/$defaultCmakeVersion/bin")) }
        System.getenv("ANDROID_HOME")?.takeIf { it.isNotBlank() }
            ?.let { add(File(it, "cmake/$defaultCmakeVersion/bin")) }
        File(sdkDir, "cmake").listFiles()?.filter { it.isDirectory }?.sortedDescending()
            ?.forEach { add(File(it, "bin")) }
    }
    return candidates.firstOrNull { File(it, "cmake$exeSuffix").isFile }
        ?: throw GradleException(
            "Unable to locate CMake ($defaultCmakeVersion) under Android SDK cmake/ directory."
        )
}

fun resolveLlvmTool(ndkDir: File, toolBaseName: String): File {
    val isWindows = System.getProperty("os.name").lowercase().contains("win")
    val hostTag = if (isWindows) "windows-x86_64" else "linux-x86_64"
    val suffix = if (isWindows) ".exe" else ""
    return File(ndkDir, "toolchains/llvm/prebuilt/$hostTag/bin/$toolBaseName$suffix")
}

val isWindowsHost = System.getProperty("os.name").lowercase().contains("win")
val exeExt = if (isWindowsHost) ".exe" else ""
val apksOutputDir = file("../APKS")

data class SystemlessChannelSpec(
    val id: String,
    val taskSuffix: String,
    val zipFileName: String,
    val cmakeBuildType: String,
    val stripBinaries: Boolean,
    val propName: String,
    val propVersion: String
)

val channels = listOf(
    SystemlessChannelSpec(
        id = "debug",
        taskSuffix = "Debug",
        zipFileName = "HE-systemless-API-debug.zip",
        cmakeBuildType = "RelWithDebInfo",
        stripBinaries = false,
        propName = "HE-systemless-API (Debug)",
        propVersion = "v$moduleVersion-debug"
    ),
    SystemlessChannelSpec(
        id = "private-stable",
        taskSuffix = "PrivateStable",
        zipFileName = "HE-systemless-API-private-stable.zip",
        cmakeBuildType = "Release",
        stripBinaries = true,
        propName = "HE-systemless-API (Private Stable)",
        propVersion = "v$moduleVersion-private"
    ),
    SystemlessChannelSpec(
        id = "public-stable",
        taskSuffix = "PublicStable",
        zipFileName = "HE-systemless-API-public-stable.zip",
        cmakeBuildType = "Release",
        stripBinaries = true,
        propName = "HE-systemless-API",
        propVersion = "v$moduleVersion"
    )
)

val packageTasks = channels.map { spec ->
    val cmakeBuildDir = layout.buildDirectory.dir("native/${spec.id}/$targetAbi")
    val stagingDir = layout.buildDirectory.dir("staging/${spec.id}")

    val configureTask = tasks.register<Exec>("configureNative${spec.taskSuffix}") {
        group = "build"
        description = "Configure CMake (arm64-v8a) for HE-systemless-API channel ${spec.id}"
        inputs.dir(file("native"))
        outputs.file(cmakeBuildDir.map { it.file("build.ninja") })
        doFirst {
            val sdkDir = resolveSdkDir()
            val ndkDir = resolveNdkDir(sdkDir)
            val cmakeBinDir = resolveCmakeBinDir(sdkDir)
            val cmakeExe = File(cmakeBinDir, "cmake$exeExt")
            val ninjaExe = File(cmakeBinDir, "ninja$exeExt")
            val toolchainFile = File(ndkDir, "build/cmake/android.toolchain.cmake")
            val outDir = cmakeBuildDir.get().asFile
            outDir.mkdirs()

            commandLine(
                cmakeExe.absolutePath,
                "-S", file("native").absolutePath,
                "-B", outDir.absolutePath,
                "-G", "Ninja",
                "-DCMAKE_MAKE_PROGRAM=${ninjaExe.absolutePath}",
                "-DCMAKE_TOOLCHAIN_FILE=${toolchainFile.absolutePath}",
                "-DANDROID_ABI=$targetAbi",
                "-DANDROID_PLATFORM=$androidPlatform",
                "-DANDROID_STL=c++_static",
                "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON",
                "-DCMAKE_BUILD_TYPE=${spec.cmakeBuildType}",
                "-DHE_MODULE_VERSION=$moduleVersion",
                "-DHE_VERSION_CODE=$moduleVersionCode",
                "-DHE_BUILD_CHANNEL=${spec.id}"
            )
        }
    }

    val buildNativeTask = tasks.register<Exec>("buildNative${spec.taskSuffix}") {
        group = "build"
        description = "Compile arm64-v8a.so and libhe_zygisk_zn.so for HE-systemless-API channel ${spec.id}"
        dependsOn(configureTask)
        inputs.dir(file("native"))
        outputs.files(
            cmakeBuildDir.map { it.file("entry/arm64-v8a.so") },
            cmakeBuildDir.map { it.file("entry_zn/libhe_zygisk_zn.so") }
        )
        doFirst {
            val sdkDir = resolveSdkDir()
            val cmakeBinDir = resolveCmakeBinDir(sdkDir)
            val cmakeExe = File(cmakeBinDir, "cmake$exeExt")
            commandLine(
                cmakeExe.absolutePath,
                "--build", cmakeBuildDir.get().asFile.absolutePath,
                "--target", "hyper_enhanced_zygisk", "he_zygisk_zn"
            )
        }
    }

    val stageTask = tasks.register("stageSystemless${spec.taskSuffix}") {
        group = "build"
        description = "Stage KernelSU module layout for channel ${spec.id}"
        dependsOn(buildNativeTask)
        inputs.files(
            cmakeBuildDir.map { it.file("entry/arm64-v8a.so") },
            cmakeBuildDir.map { it.file("entry_zn/libhe_zygisk_zn.so") },
            file("module/customize.sh"),
            file("module/post-fs-data.sh"),
            file("module/service.sh"),
            file("module/systemless_mount.sh"),
            file("module/zn_modules.txt"),
            file("LICENSE")
        )
        outputs.dir(stagingDir)

        doLast {
            val root = stagingDir.get().asFile
            root.deleteRecursively()
            File(root, "zygisk").mkdirs()
            File(root, "lib/$targetAbi").mkdirs()

            // Write Unix-LF module.prop
            val moduleProp = buildString {
                append("id=$moduleId\n")
                append("name=${spec.propName}\n")
                append("version=${spec.propVersion}\n")
                append("versionCode=$moduleVersionCode\n")
                append("author=HyperEnhanced\n")
                append("description=Unified Systemless Partition Overlay/Bind API + Zygisk v4 & Zygisk Next hyos_runtime backend for HyperEnhanced (arm64-v8a, Android 15+, GPL-3.0-or-later).\n")
            }
            File(root, "module.prop").writeText(moduleProp, Charsets.UTF_8)

            // Normalize shell scripts & manifest to Unix LF
            listOf("customize.sh", "post-fs-data.sh", "service.sh", "systemless_mount.sh", "zn_modules.txt").forEach { name ->
                val text = file("module/$name").readText(Charsets.UTF_8).replace("\r\n", "\n")
                File(root, name).writeText(text, Charsets.UTF_8)
            }

            file("LICENSE").copyTo(File(root, "LICENSE"), overwrite = true)

            val builtSo = cmakeBuildDir.get().file("entry/arm64-v8a.so").asFile
            val builtZnSo = cmakeBuildDir.get().file("entry_zn/libhe_zygisk_zn.so").asFile
            val stagedSo = File(root, "zygisk/arm64-v8a.so")
            val stagedZnSo = File(root, "lib/$targetAbi/libhe_zygisk_zn.so")
            builtSo.copyTo(stagedSo, overwrite = true)
            builtZnSo.copyTo(stagedZnSo, overwrite = true)

            if (spec.stripBinaries) {
                val sdkDir = resolveSdkDir()
                val ndkDir = resolveNdkDir(sdkDir)
                val stripTool = resolveLlvmTool(ndkDir, "llvm-strip")
                if (stripTool.isFile) {
                    listOf(stagedSo, stagedZnSo).forEach { bin ->
                        val proc = ProcessBuilder(stripTool.absolutePath, "--strip-unneeded", bin.absolutePath)
                            .redirectErrorStream(true)
                            .start()
                        val out = proc.inputStream.bufferedReader().readText()
                        val rc = proc.waitFor()
                        if (rc != 0) {
                            throw GradleException("llvm-strip failed on ${bin.name} (rc=$rc): $out")
                        }
                    }
                }
            }
        }
    }

    tasks.register<Zip>("packageSystemless${spec.taskSuffix}") {
        group = "distribution"
        description = "Build and package ${spec.zipFileName} into ../APKS/"
        dependsOn(stageTask)
        archiveFileName.set(spec.zipFileName)
        destinationDirectory.set(apksOutputDir)
        isPreserveFileTimestamps = false
        isReproducibleFileOrder = true

        from(stagingDir) {
            exclude(
                "zygisk/arm64-v8a.so",
                "lib/arm64-v8a/libhe_zygisk_zn.so",
                "customize.sh",
                "post-fs-data.sh",
                "service.sh",
                "systemless_mount.sh"
            )
            filePermissions { unix("rw-r--r--") }
            dirPermissions { unix("rwxr-xr-x") }
        }
        from(stagingDir) {
            include(
                "zygisk/arm64-v8a.so",
                "lib/arm64-v8a/libhe_zygisk_zn.so",
                "customize.sh",
                "post-fs-data.sh",
                "service.sh",
                "systemless_mount.sh"
            )
            filePermissions { unix("rwxr-xr-x") }
            dirPermissions { unix("rwxr-xr-x") }
        }
    }
}

tasks.register("packageAllSystemless") {
    group = "distribution"
    description = "Build and package all HE-systemless-API KernelSU ZIP channels into ../APKS/"
    dependsOn(packageTasks)
}
