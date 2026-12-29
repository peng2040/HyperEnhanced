/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
#include "cli_ipc.h"

#include "cli_exec.h"

#include <cstdlib>
#include <cstring>

namespace he::cli {

namespace {

std::string escape_content_extra_value(const std::string &raw) {
    std::string out;
    out.reserve(raw.size() + 8);
    for (char ch : raw) {
        if (ch == '\r' || ch == '\n') {
            out.push_back(' ');
        } else if (ch == '\\' || ch == ':') {
            out.push_back('\\');
            out.push_back(ch);
        } else {
            out.push_back(ch);
        }
    }
    return out;
}

// Parses top-level keys from Android `Result: Bundle[{k1=v1, k2=v2, ...}]`.
// Respects nested JSON braces/brackets/quotes inside `payload=...`.
bool parse_android_bundle(const std::string &raw_out, IpcResponse &resp) {
    const size_t start = raw_out.find("Bundle[{");
    if (start == std::string::npos) {
        return false;
    }
    const size_t body_start = start + 8;
    const size_t end = raw_out.rfind("}]");
    if (end == std::string::npos || end < body_start) {
        return false;
    }

    const std::string body = raw_out.substr(body_start, end - body_start);
    if (body.empty()) {
        return false;
    }

    // Known keys returned by DebugCommandProvider:
    // ok, code, format, payload, ts, error
    auto is_known_key_at = [&](size_t pos) -> bool {
        static constexpr const char *kKnownKeys[] = {
            "ok=", "code=", "format=", "payload=", "ts=", "error=",
        };
        for (const char *k : kKnownKeys) {
            const size_t klen = std::strlen(k);
            if (pos + klen <= body.size() && body.compare(pos, klen, k) == 0) {
                return true;
            }
        }
        return false;
    };

    bool saw_any_key = false;
    size_t pos = 0;
    while (pos < body.size()) {
        while (pos < body.size() && (body[pos] == ' ' || body[pos] == ',')) ++pos;
        if (pos >= body.size()) break;

        const size_t eq = body.find('=', pos);
        if (eq == std::string::npos) break;

        const std::string key = body.substr(pos, eq - pos);
        const size_t val_start = eq + 1;

        // Scan forward tracking nested {} / [] / "" until ", <known_key>=" or end of body.
        size_t cur = val_start;
        int brace_depth = 0;
        int bracket_depth = 0;
        bool in_quotes = false;
        while (cur < body.size()) {
            const char ch = body[cur];
            if (in_quotes) {
                if (ch == '\\' && cur + 1 < body.size()) {
                    cur += 2;
                    continue;
                }
                if (ch == '"') in_quotes = false;
                ++cur;
                continue;
            }
            if (ch == '"') {
                in_quotes = true;
                ++cur;
                continue;
            }
            if (ch == '{') {
                ++brace_depth;
            } else if (ch == '}' && brace_depth > 0) {
                --brace_depth;
            } else if (ch == '[') {
                ++bracket_depth;
            } else if (ch == ']' && bracket_depth > 0) {
                --bracket_depth;
            } else if (ch == ',' && brace_depth == 0 && bracket_depth == 0) {
                size_t next = cur + 1;
                while (next < body.size() && body[next] == ' ') ++next;
                if (is_known_key_at(next)) {
                    break;
                }
            }
            ++cur;
        }

        const std::string val = body.substr(val_start, cur - val_start);
        saw_any_key = true;

        if (key == "ok") {
            resp.ok = (val == "true" || val == "1");
        } else if (key == "code") {
            resp.code = static_cast<int>(std::strtol(val.c_str(), nullptr, 10));
        } else if (key == "format") {
            resp.format = val;
        } else if (key == "payload") {
            resp.payload = val;
        } else if (key == "error") {
            resp.error = (val == "null") ? "" : val;
        } else if (key == "ts") {
            resp.ts = static_cast<int64_t>(std::strtoll(val.c_str(), nullptr, 10));
        }

        pos = cur;
        if (pos < body.size() && body[pos] == ',') ++pos;
    }

    return saw_any_key;
}

}  // namespace

IpcResponse call_debug_provider(const std::string &method,
                                const std::string &arg,
                                const std::vector<IpcExtra> &extras) {
    IpcResponse resp{};

    std::vector<std::string> cmd_args;
    cmd_args.push_back("call");
    cmd_args.push_back("--uri");
    cmd_args.push_back(kDebugProviderUri);
    cmd_args.push_back("--method");
    cmd_args.push_back(method);
    if (!arg.empty()) {
        cmd_args.push_back("--arg");
        cmd_args.push_back(arg);
    }

    cmd_args.push_back("--extra");
    cmd_args.push_back(std::string("source:s:") + kCliSourceName);
    cmd_args.push_back("--extra");
    cmd_args.push_back("cli_protocol:i:1");

    for (const auto &extra : extras) {
        cmd_args.push_back("--extra");
        cmd_args.push_back(
            extra.key + ":" + extra.type + ":" + escape_content_extra_value(extra.value));
    }

    const ExecResult exec_res = exec_capture("/system/bin/content", cmd_args, 512 * 1024);
    if (!exec_res.spawned) {
        resp.ipc_reachable = false;
        resp.code = kExitIpcUnavailable;
        resp.error = "Failed to execute /system/bin/content";
        return resp;
    }

    const std::string combined = exec_res.stdout_data + "\n" + exec_res.stderr_data;
    if (combined.find("SecurityException") != std::string::npos ||
        combined.find("Permission Denial") != std::string::npos) {
        resp.ipc_reachable = false;
        resp.code = kExitDenied;
        resp.error = "Permission denied accessing DebugCommandProvider (requires android.permission.DUMP or root/shell)";
        return resp;
    }

    if (combined.find("No result found") != std::string::npos ||
        combined.find("Could not find provider") != std::string::npos ||
        combined.find("Unknown authority") != std::string::npos) {
        resp.ipc_reachable = false;
        resp.code = kExitIpcUnavailable;
        resp.error = "DebugCommandProvider is not registered or main App is unavailable";
        return resp;
    }

    if (!parse_android_bundle(exec_res.stdout_data, resp)) {
        resp.ipc_reachable = false;
        resp.code = kExitIpcUnavailable;
        resp.error = "DebugCommandProvider returned no parseable Bundle response";
        return resp;
    }

    resp.ipc_reachable = true;
    return resp;
}

int map_provider_code_to_exit(bool ok, int code) {
    if (ok && code == 0) return kExitOk;
    if (code == -403 || code == 403 || code == kExitDenied) return kExitDenied;
    if (code == kExitUsage) return kExitUsage;
    if (code == kExitIpcUnavailable) return kExitIpcUnavailable;
    if (code == kExitFuseOrMismatch) return kExitFuseOrMismatch;
    return ok ? kExitOk : kExitError;
}

}  // namespace he::cli
