/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Generic HyperOS 4 Rust Runtime (hyos_spawner) native target dispatcher
 * for HyperEnhanced.
 */
#pragma once

#include "native_api_types.h"
#include <cstddef>

namespace mihelper {
    struct HyosTarget {
        const char *process_name;
        void (*start)(const NativeApiEntries *);
        void (*on_library_loaded)(const char *);
    };

    // Registers a caller-owned target descriptor table (typically static storage
    // in the shared library entry point). Passing nullptr or 0 clears the table.
    void register_hyos_targets(const HyosTarget *targets, size_t count);

    bool read_process_name(char *out, size_t cap);
    bool is_hyos_spawner_process();

    void start_hyos_runtime(const NativeApiEntries *entries);
    void notify_hyos_library_loaded(const char *name);
}
