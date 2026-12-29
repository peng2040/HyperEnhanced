# SPDX-License-Identifier: GPL-3.0-or-later
add_library(he_zygisk_companion STATIC
    companion_service.cpp
)

set_target_properties(he_zygisk_companion PROPERTIES POSITION_INDEPENDENT_CODE ON)
target_include_directories(he_zygisk_companion PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}")
target_compile_features(he_zygisk_companion PUBLIC cxx_std_20)
target_compile_options(he_zygisk_companion PRIVATE
    -Wall -Wextra -Werror -fvisibility=hidden -fno-exceptions -fno-rtti
)
target_link_libraries(he_zygisk_companion PUBLIC he_zygisk_core)
