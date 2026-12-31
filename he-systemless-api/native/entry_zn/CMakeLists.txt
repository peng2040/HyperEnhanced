# SPDX-License-Identifier: GPL-3.0-or-later
add_library(he_zygisk_zn SHARED
    zn_hyos_entry.cpp
)

set_target_properties(he_zygisk_zn PROPERTIES
    PREFIX "lib"
    OUTPUT_NAME "he_zygisk_zn"
    SUFFIX ".so"
)

target_include_directories(he_zygisk_zn PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}")
target_compile_features(he_zygisk_zn PRIVATE cxx_std_20)
target_compile_options(he_zygisk_zn PRIVATE
    -Wall -Wextra -Werror -fvisibility=hidden -fno-exceptions -fno-rtti
)
target_link_options(he_zygisk_zn PRIVATE
    "-Wl,--version-script=${HE_ZYGISK_ROOT}/exports_zn.map"
    -Wl,-z,max-page-size=16384
    -Wl,-z,relro
    -Wl,-z,now
    -Wl,--no-undefined
)
target_link_libraries(he_zygisk_zn PRIVATE
    he_zygisk_target_health_beacon
    he_zygisk_companion
    he_zygisk_core
    log
)
