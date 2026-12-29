add_library(hyos_target_miuihome STATIC
    home_image.cpp
    home_metrics.cpp
    home_runtime.cpp
    gesture/predictive_back_progress.cpp
    resolvers/predictive_back_resolver.cpp
)

set_target_properties(hyos_target_miuihome PROPERTIES POSITION_INDEPENDENT_CODE ON)

# Strictly expose only targets/miuihome/ (plus hyos_core via PUBLIC link).
target_include_directories(hyos_target_miuihome PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}")
target_compile_options(hyos_target_miuihome PRIVATE
    -Wall -Wextra -Werror -fvisibility=hidden -fno-exceptions -fno-rtti
)
target_link_libraries(hyos_target_miuihome PUBLIC hyos_core)
