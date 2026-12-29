# SPDX-License-Identifier: GPL-3.0-or-later
add_library(he_zygisk_target_health_beacon STATIC
    health_beacon.cpp
)

set_target_properties(he_zygisk_target_health_beacon PROPERTIES POSITION_INDEPENDENT_CODE ON)
target_include_directories(he_zygisk_target_health_beacon PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}")
target_compile_features(he_zygisk_target_health_beacon PUBLIC cxx_std_20)
target_compile_options(he_zygisk_target_health_beacon PRIVATE
    -Wall -Wextra -Werror -fvisibility=hidden -fno-exceptions -fno-rtti
)
target_link_libraries(he_zygisk_target_health_beacon PUBLIC he_zygisk_core)
