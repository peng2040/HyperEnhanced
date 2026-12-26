/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Adapted from XiaomiHelper / Hyper Helper (https://github.com/HowieHChen/XiaomiHelper)
 * Copyright (C) 2026 HowieHChen, howie.dev@outlook.com
 * Modified for HyperEnhanced (2026-12-26):
 *   - Dispatches through generic HyperOS Rust Runtime (hyos_spawner) router.
 */
#include "entry/native_api.h"
#include "core/hyos_runtime.h"

namespace {
    const NativeApiEntries *backend = nullptr;

    void library_loaded(const char *name, void *) {
        mihelper::start_hyos_runtime(backend);
        mihelper::notify_hyos_library_loaded(name);
    }
}

extern "C" __attribute__((visibility("default"), used))
LibraryLoaded native_init(const NativeApiEntries *entries) {
    if (!entries || !entries->hook_func || !entries->unhook_func) return nullptr;
    backend = entries;
    mihelper::start_hyos_runtime(entries);
    return library_loaded;
}
