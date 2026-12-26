/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Generic HyperOS 4 Rust Runtime (hyos_spawner) native target dispatcher
 * for HyperEnhanced.
 */
#pragma once

#include "entry/native_api.h"
#include <cstddef>

namespace mihelper {
    bool read_process_name(char *out, size_t cap);
    bool is_hyos_spawner_process();

    void start_hyos_runtime(const NativeApiEntries *entries);
    void notify_hyos_library_loaded(const char *name);
}
