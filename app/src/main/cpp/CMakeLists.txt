cmake_minimum_required(VERSION 3.22)
project(hyper_enhanced_home LANGUAGES C CXX ASM)
if(NOT ANDROID OR NOT ANDROID_ABI STREQUAL "arm64-v8a")
    message(FATAL_ERROR "The HyperOS Home predictive back backend requires Android arm64-v8a")
endif()

find_package(shadowhook REQUIRED CONFIG)

add_library(hyper_enhanced_home SHARED
    entry/native_entry.cpp
    core/clock.cpp
    core/hyos_runtime.cpp
    core/log.cpp
    core/image.cpp
    core/instruction_hook.cpp
    core/memory_guard.cpp
    core/memory_reader.cpp
    core/shadowhook_loader.cpp
    core/resolve/elf_snapshot.cpp
    targets/miuihome/home_image.cpp
    targets/miuihome/home_metrics.cpp
    targets/miuihome/home_runtime.cpp
    targets/miuihome/gesture/predictive_back_progress.cpp
    targets/miuihome/resolvers/predictive_back_resolver.cpp)

target_include_directories(hyper_enhanced_home PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}")
target_compile_features(hyper_enhanced_home PRIVATE cxx_std_20)
target_compile_options(hyper_enhanced_home PRIVATE
    -Wall -Wextra -Werror -fvisibility=hidden -fno-exceptions -fno-rtti)
target_link_options(hyper_enhanced_home PRIVATE
    "-Wl,--version-script=${CMAKE_CURRENT_SOURCE_DIR}/exports.map"
    -Wl,-z,max-page-size=16384 -Wl,-z,relro -Wl,-z,now -Wl,--no-undefined)
file(WRITE "${CMAKE_CURRENT_BINARY_DIR}/sibling-runpath.rsp"
        "-rpath=$ORIGIN\n")
target_link_options(hyper_enhanced_home PRIVATE "-Wl,@${CMAKE_CURRENT_BINARY_DIR}/sibling-runpath.rsp")
target_link_libraries(hyper_enhanced_home PRIVATE log dl shadowhook::shadowhook)
