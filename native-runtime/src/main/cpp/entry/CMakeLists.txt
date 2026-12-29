add_library(hyper_enhanced_home SHARED
    native_entry.cpp
)

target_include_directories(hyper_enhanced_home PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}")
target_compile_options(hyper_enhanced_home PRIVATE
    -Wall -Wextra -Werror -fvisibility=hidden -fno-exceptions -fno-rtti
)
target_link_options(hyper_enhanced_home PRIVATE
    "-Wl,--version-script=${HYPER_NATIVE_ROOT}/exports.map"
    -Wl,-z,max-page-size=16384 -Wl,-z,relro -Wl,-z,now -Wl,--no-undefined
)
file(WRITE "${CMAKE_CURRENT_BINARY_DIR}/sibling-runpath.rsp"
    "-rpath=$ORIGIN\n"
)
target_link_options(hyper_enhanced_home PRIVATE
    "-Wl,@${CMAKE_CURRENT_BINARY_DIR}/sibling-runpath.rsp"
)
target_link_libraries(hyper_enhanced_home PRIVATE
    hyos_target_miuihome
    hyos_core
    shadowhook::shadowhook
    log
    dl
)
