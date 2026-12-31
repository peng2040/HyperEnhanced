/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
#include "config_store.h"

#include "atomic_io.h"
#include "json_util.h"
#include "module_meta.h"

#include <cstddef>

namespace he::core {

void read_runtime_config_from_disk(RuntimeConfigState &out) {
    out = RuntimeConfigState{};
    out.disabled = file_exists(kZygiskDisablePath);

    char buffer[16384]{};
    size_t len = 0;
    if (!read_bounded_file(kSystemHookConfigPath, buffer, sizeof(buffer), len)) {
        out.config_present = false;
        out.global_enabled = true;
        return;
    }

    out.config_present = true;
    out.global_enabled = parse_json_bool(buffer, len, "globalEnabled", true);
    out.host_verbose_log = parse_json_bool(buffer, len, "hostVerboseLog", false);
    out.log_level = parse_json_int(buffer, len, "superLyricLogLevel", 1);
}

}  // namespace he::core
