cmake_minimum_required(VERSION 3.22)
project(hyper_enhanced_home LANGUAGES C CXX ASM)

if(NOT ANDROID OR NOT ANDROID_ABI STREQUAL "arm64-v8a")
    message(FATAL_ERROR "The HyperOS Home predictive back backend requires Android arm64-v8a")
endif()

find_package(shadowhook REQUIRED CONFIG)

set(HYPER_NATIVE_ROOT "${CMAKE_CURRENT_SOURCE_DIR}")

# Strict unidirectional static-library layering:
#   hyos_core (zero target/entry knowledge)
#     <- hyos_target_miuihome (reuses core config/status utilities)
#       <- hyper_enhanced_home (explicitly registers targets, exports native_init only)
add_subdirectory(core)
add_subdirectory(targets/miuihome)
add_subdirectory(entry)
