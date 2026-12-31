# SPDX-License-Identifier: GPL-3.0-or-later
cmake_minimum_required(VERSION 3.22)
project(he_zygisk LANGUAGES C CXX)

if(NOT ANDROID OR NOT ANDROID_ABI STREQUAL "arm64-v8a")
    message(FATAL_ERROR "HE-systemless-API requires Android arm64-v8a")
endif()

set(HE_MODULE_VERSION "1.2.0-RC1" CACHE STRING "HE-systemless-API module version")
set(HE_VERSION_CODE "6" CACHE STRING "HE-systemless-API module versionCode")
set(HE_BUILD_CHANNEL "debug" CACHE STRING "HE-systemless-API build channel")

set(HE_ZYGISK_ROOT "${CMAKE_CURRENT_SOURCE_DIR}")

# Strict unidirectional dual-runtime layering:
#   he_zygisk_core (Zygisk v4 + Zygisk Next hyos_runtime ABI, logging, config, protocol, registry)
#     <- he_zygisk_target_health_beacon (ART/Zygisk v4 + hyos_runtime heartbeat probes)
#     <- he_zygisk_companion (restricted root daemon handler, merges dual-runtime status)
#       <- hyper_enhanced_zygisk (SHARED -> zygisk/arm64-v8a.so, exports.map only)
#       <- he_zygisk_zn          (SHARED -> lib/arm64-v8a/libhe_zygisk_zn.so, exports_zn.map only)
add_subdirectory(core)
add_subdirectory(targets/health_beacon)
add_subdirectory(companion)
add_subdirectory(entry)
add_subdirectory(entry_zn)
