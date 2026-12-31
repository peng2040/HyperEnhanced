/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Independent minimal C/C++ ABI interoperability declarations for the public
 * Zygisk Next native module & HyperOS Rust Runtime (hyos_runtime) calling
 * convention. Written strictly for interoperability; no Zygisk Next source
 * code or binaries are copied or redistributed.
 */
#pragma once

#include <cstddef>
#include <cstdint>

namespace he::zn {

inline constexpr int kApiVersion = 4;
inline constexpr int kHyosApiVersion = 1;
inline constexpr int kSuccess = 0;
inline constexpr int kFailed = 1;

struct ZnSymbolResolver;
struct ZnRuntime;

enum ZnRuntimeType : int {
    kHyos = 1,
};

struct ZnApi {
    int (*pltHook)(void *base_addr, const char *symbol, void *hook_handler, void **original);
    int (*inlineHook)(void *target, void *addr, void **original);
    int (*inlineUnhook)(void *target);

    ZnSymbolResolver *(*newSymbolResolver)(const char *path, void *base_addr);
    void (*freeSymbolResolver)(ZnSymbolResolver *resolver);
    void *(*getBaseAddress)(ZnSymbolResolver *resolver);
    void *(*symbolLookup)(ZnSymbolResolver *resolver, const char *name, bool prefix, size_t *size);
    void (*forEachSymbols)(ZnSymbolResolver *resolver,
                           bool (*callback)(const char *name, void *addr, size_t size, void *data),
                           void *data);

    int (*connectCompanion)(void *handle);
    const ZnRuntime *(*getRuntime)(void);
};

struct ZnModule {
    int target_api_version;
    void (*onModuleLoaded)(void *self_handle, const ZnApi *api);
};

struct ZnHyosAppSpecializeArgs {
    const char *process_name;
    const char *package_name;
    const char *se_info;
};

struct ZnHyosModule {
    int target_api_version;
    void (*onAppSpecialized)(const ZnHyosAppSpecializeArgs *args);
};

struct ZnRuntime {
    ZnRuntimeType type;
    int api_version;
    int (*registerModule)(const void *module);
};

struct ZnCompanionModule {
    int target_api_version;
    void (*onCompanionLoaded)(void);
    void (*onModuleConnected)(int fd);
};

}  // namespace he::zn
