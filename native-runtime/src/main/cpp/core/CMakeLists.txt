add_library(hyos_core STATIC
    clock.cpp
    hyos_runtime.cpp
    image.cpp
    instruction_hook.cpp
    log.cpp
    memory_guard.cpp
    memory_reader.cpp
    native_config_store.cpp
    native_status_writer.cpp
    shadowhook_loader.cpp
    resolve/elf_snapshot.cpp
)

set_target_properties(hyos_core PROPERTIES POSITION_INDEPENDENT_CODE ON)

# Strictly expose only core/ so hyos_core cannot include targets/ or entry/.
target_include_directories(hyos_core PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}")
target_compile_features(hyos_core PUBLIC cxx_std_20)
target_compile_options(hyos_core PRIVATE
    -Wall -Wextra -Werror -fvisibility=hidden -fno-exceptions -fno-rtti
)
target_link_libraries(hyos_core PUBLIC shadowhook::shadowhook log dl)
