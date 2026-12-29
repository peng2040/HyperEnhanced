/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Online IPC client calling main App DebugCommandProvider via /system/bin/content.
 * Contract keys: ok (bool), code (int), format (string), payload (string), ts (long), error (string).
 */
#pragma once

#include "cli_types.h"

#include <cstdint>
#include <string>
#include <utility>
#include <vector>

namespace he::cli {

struct IpcExtra {
    std::string key;
    char type;  // 's' = string, 'i' = int, 'b' = bool
    std::string value;
};

struct IpcResponse {
    bool ipc_reachable = false;
    bool ok = false;
    int code = kExitIpcUnavailable;
    std::string format = "json";
    std::string payload;
    std::string error;
    int64_t ts = 0;
};

IpcResponse call_debug_provider(const std::string &method,
                                const std::string &arg,
                                const std::vector<IpcExtra> &extras);

int map_provider_code_to_exit(bool ok, int code);

}  // namespace he::cli
