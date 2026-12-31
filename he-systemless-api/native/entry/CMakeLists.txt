# SPDX-License-Identifier: GPL-3.0-or-later
add_library(hyper_enhanced_zygisk SHARED
    zygisk_entry.cpp
)

set_target_properties(hyper_enhanced_zygisk PROPERTIES
    PREFIX ""
    OUTPUT_NAME "arm64-v8a"
    SUFFIX ".so"
)

target_include_directories(hyper_enhanced_zygisk PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}")
target_compile_features(hyper_enhanced_zygisk PRIVATE cxx_std_20)
target_compile_options(hyper_enhanced_zygisk PRIVATE
    -Wall -Wextra -Werror -fvisibility=hidden -fno-exceptions -fno-rtti
)
target_link_options(hyper_enhanced_zygisk PRIVATE
    "-Wl,--version-script=${HE_ZYGISK_ROOT}/exports.map"
    -Wl,-z,max-page-size=16384
    -Wl,-z,relro
    -Wl,-z,now
    -Wl,--no-undefined
)
target_link_libraries(hyper_enhanced_zygisk PRIVATE
    he_zygisk_target_health_beacon
    he_zygisk_companion
    he_zygisk_core
    log
)
