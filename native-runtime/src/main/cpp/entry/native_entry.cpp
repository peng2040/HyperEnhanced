/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Adapted from XiaomiHelper / Hyper Helper (https://github.com/HowieHChen/XiaomiHelper)
 * Copyright (C) 2026 HowieHChen, howie.dev@outlook.com
 * Modified for HyperEnhanced (2026-12-26):
 *   - Dispatches through generic HyperOS Rust Runtime (hyos_spawner) router.
 *   - Explicitly registers target descriptors here to avoid --whole-archive.
 */
#include "native_api.h"
#include "home_runtime.h"
#include "hyos_runtime.h"
#include <mutex>

namespace {
    const NativeApiEntries *backend = nullptr;

    void ensure_targets_registered() {
        static mihelper::HyosTarget kTargets[1]{};
        static std::once_flag once;
        std::call_once(once, [] {
            kTargets[0] = mihelper::miuihome_hyos_target();
            mihelper::register_hyos_targets(kTargets, sizeof(kTargets) / sizeof(kTargets[0]));
        });
    }

    void library_loaded(const char *name, void *) {
        mihelper::start_hyos_runtime(backend);
        mihelper::notify_hyos_library_loaded(name);
    }
}

extern "C" __attribute__((visibility("default"), used))
LibraryLoaded native_init(const NativeApiEntries *entries) {
    if (!entries || !entries->hook_func || !entries->unhook_func) return nullptr;
    ensure_targets_registered();
    backend = entries;
    mihelper::start_hyos_runtime(entries);
    return library_loaded;
}
