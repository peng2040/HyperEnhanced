/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Read-only loader for /data/system/hyper_enhanced/hook_config.json and
 * kill-switch check for /data/system/hyper_enhanced/zygisk_disable.
 */
#pragma once

#include <cstdint>

namespace he::core {

struct RuntimeConfigState {
    bool disabled = false;          // true if zygisk_disable exists
    bool config_present = false;    // true if hook_config.json exists and is readable
    bool global_enabled = true;     // defaults to true when config file is absent (M1 beacon)
    bool host_verbose_log = false;
    int32_t log_level = 1;          // 0=V, 1=I, 2=W, 3=E
};

// Reads kill-switch and system hook_config.json read-only (must be called in root context).
void read_runtime_config_from_disk(RuntimeConfigState &out);

}  // namespace he::core
