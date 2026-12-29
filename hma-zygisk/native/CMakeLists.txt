# SPDX-License-Identifier: GPL-3.0-or-later
cmake_minimum_required(VERSION 3.22)
project(hyper_enhanced_zygisk LANGUAGES C CXX)

if(NOT ANDROID OR NOT ANDROID_ABI STREQUAL "arm64-v8a")
    message(FATAL_ERROR "HyperEnhanced Zygisk backend requires Android arm64-v8a")
endif()

set(HE_MODULE_VERSION "1.1.0-RC1" CACHE STRING "HyperEnhanced Zygisk module version")
set(HE_VERSION_CODE "5" CACHE STRING "HyperEnhanced Zygisk module versionCode")
set(HE_BUILD_CHANNEL "debug" CACHE STRING "HyperEnhanced Zygisk build channel")

set(HE_ZYGISK_ROOT "${CMAKE_CURRENT_SOURCE_DIR}")

# Strict unidirectional static-library layering (mirrors :native-runtime):
#   he_zygisk_core (zero target/companion/entry knowledge)
#     <- he_zygisk_target_health_beacon (unidirectional -> core)
#     <- he_zygisk_companion (restricted root daemon handler, unidirectional -> core)
#       <- hyper_enhanced_zygisk (SHARED -> zygisk/arm64-v8a.so, exports.map only)
#   he_zygisk_core
#     <- hectl (arm64-v8a CLI binary -> system/bin/hectl)
add_subdirectory(core)
add_subdirectory(targets/health_beacon)
add_subdirectory(companion)
add_subdirectory(entry)
add_subdirectory(hectl)
