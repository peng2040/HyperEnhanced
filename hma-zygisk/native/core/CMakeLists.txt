# SPDX-License-Identifier: GPL-3.0-or-later
add_library(he_zygisk_core STATIC
    atomic_io.cpp
    clock.cpp
    companion_protocol.cpp
    config_store.cpp
    json_util.cpp
    log.cpp
    target_registry.cpp
)

set_target_properties(he_zygisk_core PROPERTIES POSITION_INDEPENDENT_CODE ON)

# Strictly expose only core/ so he_zygisk_core cannot include targets/, companion/, or entry/.
target_include_directories(he_zygisk_core PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}")
target_compile_features(he_zygisk_core PUBLIC cxx_std_20)
target_compile_definitions(he_zygisk_core PUBLIC
    HE_MODULE_VERSION="${HE_MODULE_VERSION}"
    HE_VERSION_CODE=${HE_VERSION_CODE}
    HE_BUILD_CHANNEL="${HE_BUILD_CHANNEL}"
)
target_compile_options(he_zygisk_core PRIVATE
    -Wall -Wextra -Werror -fvisibility=hidden -fno-exceptions -fno-rtti
)
target_link_libraries(he_zygisk_core PUBLIC log)
