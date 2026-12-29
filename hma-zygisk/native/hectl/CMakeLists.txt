# SPDX-License-Identifier: GPL-3.0-or-later
add_executable(hectl
    cli_exec.cpp
    cli_ipc.cpp
    cli_offline.cpp
    main.cpp
)

target_include_directories(hectl PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}")
target_compile_features(hectl PRIVATE cxx_std_20)
target_compile_options(hectl PRIVATE
    -Wall -Wextra -Werror -fno-exceptions -fno-rtti -fPIE
)
target_link_options(hectl PRIVATE
    -pie
    -Wl,-z,max-page-size=16384
    -Wl,-z,relro
    -Wl,-z,now
    -Wl,--no-undefined
)
target_link_libraries(hectl PRIVATE
    he_zygisk_core
    log
)
