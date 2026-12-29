/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
#include "cli_offline.h"

#include "atomic_io.h"
#include "cli_exec.h"
#include "clock.h"
#include "config_store.h"
#include "json_util.h"
#include "log.h"
#include "module_meta.h"

#include <algorithm>
#include <cerrno>
#include <cstdio>
#include <cstring>
#include <dirent.h>
#include <fcntl.h>
#include <sys/stat.h>
#include <unistd.h>

namespace he::cli {

namespace {

struct StatusEntry {
    std::string pkg;
    std::string unit_id;
    std::string path;
    std::string state;
    bool ok = false;
    bool circuit_broken = false;
    int slow_calls = 0;
    int64_t init_cost_ms = -1;
    int64_t ts = 0;
    std::string error;
};

std::string read_file_string(const std::string &path, size_t max_bytes = 64 * 1024) {
    std::string buf(max_bytes, '\0');
    size_t out_len = 0;
    if (!core::read_bounded_file(path.c_str(), buf.data(), buf.size(), out_len)) {
        return "";
    }
    buf.resize(out_len);
    return buf;
}

std::string get_system_prop(const std::string &prop_name) {
    const ExecResult res = exec_capture("/system/bin/getprop", {prop_name}, 4096);
    if (!res.spawned || res.exit_code != 0) return "";
    std::string s = res.stdout_data;
    while (!s.empty() && (s.back() == '\n' || s.back() == '\r' || s.back() == ' ')) {
        s.pop_back();
    }
    return s;
}

void scan_status_dir(const std::string &pkg,
                     const std::string &dir_path,
                     std::vector<StatusEntry> &out) {
    DIR *d = opendir(dir_path.c_str());
    if (!d) return;

    struct dirent *ent = nullptr;
    while ((ent = readdir(d)) != nullptr) {
        const std::string name = ent->d_name;
        const bool is_unit =
            name.rfind("hyper_enhanced_status_", 0) == 0 &&
            name.size() > 27 &&
            name.compare(name.size() - 5, 5, ".json") == 0;
        const bool is_legacy = (name == "hyper_enhanced_hook_status.json");
        if (!is_unit && !is_legacy) continue;

        const std::string full_path = dir_path + "/" + name;
        const std::string content = read_file_string(full_path, 16384);
        if (content.empty()) continue;

        StatusEntry item{};
        item.pkg = pkg;
        item.path = redact_string(full_path);
        if (is_unit) {
            item.unit_id = name.substr(22, name.size() - 27);
        } else {
            item.unit_id = pkg;
        }

        char parsed_unit[64]{};
        if (core::parse_json_string(content.c_str(), content.size(), "unitId",
                                    parsed_unit, sizeof(parsed_unit)) &&
            parsed_unit[0] != '\0') {
            item.unit_id = parsed_unit;
        }

        char state_buf[32]{};
        if (core::parse_json_string(content.c_str(), content.size(), "state",
                                    state_buf, sizeof(state_buf)) &&
            state_buf[0] != '\0') {
            item.state = state_buf;
        } else {
            const bool ok_flag = core::parse_json_bool(content.c_str(), content.size(), "ok", false);
            const bool partial_flag = core::parse_json_bool(content.c_str(), content.size(), "partial", false);
            item.state = !ok_flag ? "FAILED" : (partial_flag ? "PARTIAL" : "OK");
        }
        item.ok = core::parse_json_bool(content.c_str(), content.size(), "ok", item.state == "OK");
        item.circuit_broken = core::parse_json_bool(content.c_str(), content.size(), "circuitBroken", false);
        item.slow_calls = core::parse_json_int(content.c_str(), content.size(), "slowCalls", 0);
        item.init_cost_ms = core::parse_json_int64(content.c_str(), content.size(), "initCostMs", -1);
        item.ts = core::parse_json_int64(content.c_str(), content.size(), "ts", 0);

        char err_buf[256]{};
        if (core::parse_json_string(content.c_str(), content.size(), "error",
                                    err_buf, sizeof(err_buf))) {
            item.error = redact_string(err_buf);
        }
        out.push_back(std::move(item));
    }
    closedir(d);
}

std::vector<StatusEntry> collect_all_host_statuses() {
    std::vector<StatusEntry> entries;

    // System-level exclusive status files under /data/system/hyper_enhanced
    scan_status_dir("system", core::kSystemConfigDir, entries);

    // Per-host CE & DE status files across known whitelisted hosts
    for (const auto &pkg : all_known_host_packages()) {
        if (pkg == "system") continue;
        scan_status_dir(pkg, "/data/data/" + pkg + "/files", entries);
        scan_status_dir(pkg, "/data/user_de/0/" + pkg + "/files", entries);
    }
    return entries;
}

std::string read_module_prop_value(const std::string &prop_content, const std::string &key) {
    const std::string prefix = key + "=";
    size_t pos = 0;
    while (pos < prop_content.size()) {
        size_t nl = prop_content.find('\n', pos);
        if (nl == std::string::npos) nl = prop_content.size();
        std::string line = prop_content.substr(pos, nl - pos);
        if (!line.empty() && line.back() == '\r') line.pop_back();
        if (line.rfind(prefix, 0) == 0) {
            return line.substr(prefix.size());
        }
        pos = nl + 1;
    }
    return "";
}

bool write_output_file(const std::string &path, const std::string &content, std::string &err_out) {
    const int fd = open(path.c_str(), O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC, 0644);
    if (fd < 0) {
        err_out = "Cannot open output path for writing: " + std::string(std::strerror(errno));
        return false;
    }
    size_t written = 0;
    while (written < content.size()) {
        const ssize_t w = write(fd, content.data() + written, content.size() - written);
        if (w < 0) {
            if (errno == EINTR) continue;
            close(fd);
            err_out = "Write failed: " + std::string(std::strerror(errno));
            return false;
        }
        written += static_cast<size_t>(w);
    }
    if (close(fd) != 0) {
        err_out = "Close failed: " + std::string(std::strerror(errno));
        return false;
    }
    return true;
}

struct LogStreamContext {
    bool json = false;
    bool no_color = false;
};

void on_logcat_line(const std::string &line, void *user_data) {
    auto *ctx = static_cast<LogStreamContext *>(user_data);
    const std::string safe = redact_string(line);
    if (ctx && ctx->json) {
        std::printf("{\"line\":\"%s\"}\n", json_escape(safe).c_str());
    } else {
        std::printf("%s\n", safe.c_str());
    }
    std::fflush(stdout);
}

std::string build_zygisk_status_json(bool &out_disabled, bool &out_version_mismatch) {
    out_disabled = core::file_exists(core::kZygiskDisablePath);
    out_version_mismatch = false;

    const std::string raw_status = read_file_string(core::kZygiskStatusPath, 8192);
    const std::string module_prop = read_file_string(core::kModulePropPath, 4096);
    const bool module_installed = !module_prop.empty();
    const std::string prop_version = read_module_prop_value(module_prop, "version");
    const std::string prop_ver_code = read_module_prop_value(module_prop, "versionCode");

    std::string status_module_ver;
    int status_api_ver = 0;
    bool status_active = false;
    int64_t status_ts = 0;
    std::string status_error;

    if (!raw_status.empty()) {
        char buf[64]{};
        if (core::parse_json_string(raw_status.c_str(), raw_status.size(), "moduleVersion",
                                    buf, sizeof(buf))) {
            status_module_ver = buf;
        }
        status_api_ver = core::parse_json_int(raw_status.c_str(), raw_status.size(), "apiVersion", 0);
        status_active = core::parse_json_bool(raw_status.c_str(), raw_status.size(), "active", false);
        status_ts = core::parse_json_int64(raw_status.c_str(), raw_status.size(), "ts", 0);
        char err_buf[256]{};
        if (core::parse_json_string(raw_status.c_str(), raw_status.size(), "error",
                                    err_buf, sizeof(err_buf))) {
            status_error = redact_string(err_buf);
        }
        if (!status_module_ver.empty() && status_module_ver != core::kModuleVersion) {
            out_version_mismatch = true;
        }
    }

    std::string out = "{";
    out += "\"moduleId\":\"" + std::string(core::kModuleId) + "\",";
    out += "\"cliVersion\":\"" + std::string(core::kModuleVersion) + "\",";
    out += "\"installed\":" + std::string(module_installed ? "true" : "false") + ",";
    out += "\"propVersion\":\"" + json_escape(prop_version) + "\",";
    out += "\"propVersionCode\":\"" + json_escape(prop_ver_code) + "\",";
    out += "\"disabled\":" + std::string(out_disabled ? "true" : "false") + ",";
    out += "\"disableFile\":\"" + std::string(core::kZygiskDisablePath) + "\",";
    out += "\"statusFilePresent\":" + std::string(!raw_status.empty() ? "true" : "false") + ",";
    out += "\"active\":" + std::string((status_active && !out_disabled) ? "true" : "false") + ",";
    out += "\"moduleVersion\":\"" + json_escape(status_module_ver) + "\",";
    out += "\"apiVersion\":" + std::to_string(status_api_ver) + ",";
    out += "\"versionMismatch\":" + std::string(out_version_mismatch ? "true" : "false") + ",";
    out += "\"ts\":" + std::to_string(status_ts) + ",";
    out += "\"error\":\"" + json_escape(status_error) + "\",";
    out += "\"rawStatus\":" + (!raw_status.empty() ? redact_string(raw_status) : std::string("null"));
    out += "}";
    return out;
}

}  // namespace

int cmd_offline_health(const GlobalOptions &opts, const std::string &filter_target) {
    bool zygisk_disabled = false;
    bool version_mismatch = false;
    const std::string zygisk_json = build_zygisk_status_json(zygisk_disabled, version_mismatch);

    core::RuntimeConfigState cfg{};
    core::read_runtime_config_from_disk(cfg);

    const auto entries = collect_all_host_statuses();
    bool any_circuit_broken = false;

    std::string units_json = "[";
    bool first = true;
    for (const auto &e : entries) {
        if (!filter_target.empty() && e.pkg != filter_target && e.unit_id != filter_target) {
            continue;
        }
        if (e.circuit_broken) any_circuit_broken = true;
        if (!first) units_json += ",";
        first = false;
        units_json += "{\"package\":\"" + json_escape(e.pkg) + "\","
                      "\"unitId\":\"" + json_escape(e.unit_id) + "\","
                      "\"state\":\"" + json_escape(e.state) + "\","
                      "\"ok\":" + std::string(e.ok ? "true" : "false") + ","
                      "\"initCostMs\":" + std::to_string(e.init_cost_ms) + ","
                      "\"slowCalls\":" + std::to_string(e.slow_calls) + ","
                      "\"circuitBroken\":" + std::string(e.circuit_broken ? "true" : "false") + ","
                      "\"ts\":" + std::to_string(e.ts) + ","
                      "\"error\":\"" + json_escape(e.error) + "\"}";
    }
    units_json += "]";

    std::string payload = "{";
    payload += "\"androidSdk\":\"" + json_escape(get_system_prop("ro.build.version.sdk")) + "\",";
    payload += "\"androidRelease\":\"" + json_escape(get_system_prop("ro.build.version.release")) + "\",";
    payload += "\"configPresent\":" + std::string(cfg.config_present ? "true" : "false") + ",";
    payload += "\"globalEnabled\":" + std::string(cfg.global_enabled ? "true" : "false") + ",";
    payload += "\"zygisk\":" + zygisk_json + ",";
    payload += "\"units\":" + units_json;
    payload += "}";

    const int exit_code = (zygisk_disabled || version_mismatch || any_circuit_broken)
                              ? kExitFuseOrMismatch
                              : kExitOk;
    if (opts.json) {
        print_envelope(opts, true, exit_code, "offline", "json", payload, true);
    } else {
        std::printf("HyperEnhanced Offline Health\n");
        std::printf("  globalEnabled : %s (configPresent=%s)\n",
                    cfg.global_enabled ? "true" : "false",
                    cfg.config_present ? "true" : "false");
        std::printf("  zygiskDisabled: %s\n", zygisk_disabled ? "true" : "false");
        std::printf("  statusUnits   : %zu\n", entries.size());
        for (const auto &e : entries) {
            if (!filter_target.empty() && e.pkg != filter_target && e.unit_id != filter_target) {
                continue;
            }
            std::printf("  - [%s] %s/%s (cost=%lldms slow=%d cb=%s)%s%s\n",
                        e.state.c_str(),
                        e.pkg.c_str(),
                        e.unit_id.c_str(),
                        static_cast<long long>(e.init_cost_ms),
                        e.slow_calls,
                        e.circuit_broken ? "true" : "false",
                        e.error.empty() ? "" : " err=",
                        e.error.c_str());
        }
    }
    return exit_code;
}

int cmd_offline_log_host(const GlobalOptions &opts,
                         bool follow,
                         const std::string &tag_filter,
                         int limit) {
    std::vector<std::string> tags;
    if (!tag_filter.empty()) {
        if (!is_whitelisted_log_tag(tag_filter)) {
            print_envelope(
                opts,
                false,
                kExitDenied,
                "offline",
                "text",
                "",
                false,
                "Policy denied (-403): log tag '" + tag_filter + "' is not in whitelist");
            return kExitDenied;
        }
        tags.push_back(tag_filter);
    } else {
        tags = whitelisted_log_tags();
    }

    std::vector<std::string> args;
    args.push_back("-v");
    args.push_back("time");
    if (!follow) {
        args.push_back("-d");
    }
    if (limit > 0) {
        args.push_back("-t");
        args.push_back(std::to_string(limit));
    }
    args.push_back("-s");
    for (const auto &t : tags) {
        args.push_back(t + ":V");
    }

    LogStreamContext ctx{.json = opts.json, .no_color = opts.no_color};
    const int rc = exec_stream_lines("/system/bin/logcat", args, on_logcat_line, &ctx);
    return (rc == 0) ? kExitOk : kExitError;
}

int cmd_offline_config_dump(const GlobalOptions &opts) {
    const std::string raw = read_file_string(core::kSystemHookConfigPath, 64 * 1024);
    if (raw.empty()) {
        print_envelope(
            opts,
            false,
            kExitError,
            "offline",
            "text",
            "",
            false,
            "System hook_config.json not found or unreadable");
        return kExitError;
    }
    const std::string safe = redact_string(raw);
    print_envelope(opts, true, kExitOk, "offline", "json", safe, true);
    return kExitOk;
}

int cmd_offline_config_diff(const GlobalOptions &opts) {
    const std::string sys_cfg = read_file_string(core::kSystemHookConfigPath, 64 * 1024);
    if (sys_cfg.empty()) {
        print_envelope(opts, false, kExitError, "offline", "text", "", false,
                       "System hook_config.json not found or unreadable");
        return kExitError;
    }

    std::string items = "[";
    bool first = true;
    int mismatch_count = 0;

    for (const auto &pkg : all_known_host_packages()) {
        if (pkg == "system") continue;
        const std::string ce_path = "/data/data/" + pkg + "/files/hyper_enhanced_hook_config.json";
        const std::string ce_cfg = read_file_string(ce_path, 64 * 1024);
        const bool ce_exists = !ce_cfg.empty();
        const bool ce_match = ce_exists && (ce_cfg == sys_cfg);
        if (ce_exists && !ce_match) ++mismatch_count;

        if (!first) items += ",";
        first = false;
        items += "{\"package\":\"" + json_escape(pkg) + "\","
                 "\"cePresent\":" + std::string(ce_exists ? "true" : "false") + ","
                 "\"ceMatch\":" + std::string(ce_match ? "true" : "false") + "}";
    }
    items += "]";

    const std::string payload =
        "{\"systemConfigBytes\":" + std::to_string(sys_cfg.size()) +
        ",\"mismatchCount\":" + std::to_string(mismatch_count) +
        ",\"hosts\":" + items + "}";
    print_envelope(opts, true, kExitOk, "offline", "json", payload, true);
    return kExitOk;
}

int cmd_offline_config_export(const GlobalOptions &opts, const std::string &out_path) {
    const std::string raw = read_file_string(core::kSystemHookConfigPath, 64 * 1024);
    if (raw.empty()) {
        print_envelope(opts, false, kExitError, "offline", "text", "", false,
                       "System hook_config.json not found or unreadable");
        return kExitError;
    }
    const std::string safe = redact_string(raw);
    std::string err;
    if (!write_output_file(out_path, safe, err)) {
        print_envelope(opts, false, kExitError, "offline", "text", "", false, err);
        return kExitError;
    }
    const std::string payload =
        "{\"exportedPath\":\"" + json_escape(redact_string(out_path)) +
        "\",\"bytes\":" + std::to_string(safe.size()) + "}";
    print_envelope(opts, true, kExitOk, "offline", "json", payload, true);
    return kExitOk;
}

int cmd_offline_switch_list(const GlobalOptions &opts) {
    return cmd_offline_config_dump(opts);
}

int cmd_offline_switch_get(const GlobalOptions &opts, const std::string &key) {
    if (!is_valid_switch_key(key)) {
        print_envelope(opts, false, kExitUsage, "offline", "text", "", false,
                       "Invalid switch key: " + key);
        return kExitUsage;
    }
    const std::string raw = read_file_string(core::kSystemHookConfigPath, 64 * 1024);
    if (raw.empty()) {
        print_envelope(opts, false, kExitError, "offline", "text", "", false,
                       "System hook_config.json not found or unreadable");
        return kExitError;
    }
    const bool found_true = core::parse_json_bool(raw.c_str(), raw.size(), key.c_str(), false);
    const bool found_false = core::parse_json_bool(raw.c_str(), raw.size(), key.c_str(), true);
    if (!found_true && found_false) {
        // Key is not a boolean; try integer
        const int64_t sentinel = -9223372036854775800LL;
        const int64_t num = core::parse_json_int64(raw.c_str(), raw.size(), key.c_str(), sentinel);
        if (num != sentinel) {
            const std::string payload =
                "{\"key\":\"" + json_escape(key) + "\",\"value\":" + std::to_string(num) + "}";
            print_envelope(opts, true, kExitOk, "offline", "json", payload, true);
            return kExitOk;
        }
        print_envelope(opts, false, kExitError, "offline", "text", "", false,
                       "Key not found in hook_config.json: " + key);
        return kExitError;
    }

    const std::string payload =
        "{\"key\":\"" + json_escape(key) + "\",\"value\":" +
        std::string(found_true ? "true" : "false") + "}";
    print_envelope(opts, true, kExitOk, "offline", "json", payload, true);
    return kExitOk;
}

int cmd_offline_host_list(const GlobalOptions &opts) {
    std::string arr = "[";
    bool first = true;
    for (const auto &pkg : all_known_host_packages()) {
        const bool protected_pkg = is_protected_package(pkg);
        const bool restartable = is_whitelisted_restart_package(pkg);
        bool installed = (pkg == "system");
        if (!installed) {
            const ExecResult r = exec_capture("/system/bin/pm", {"path", pkg}, 4096);
            installed = r.spawned && r.exit_code == 0 && r.stdout_data.find("package:") != std::string::npos;
        }
        if (!first) arr += ",";
        first = false;
        arr += "{\"package\":\"" + json_escape(pkg) + "\","
               "\"installed\":" + std::string(installed ? "true" : "false") + ","
               "\"protected\":" + std::string(protected_pkg ? "true" : "false") + ","
               "\"restartable\":" + std::string(restartable ? "true" : "false") + "}";
    }
    arr += "]";
    print_envelope(opts, true, kExitOk, "offline", "json", arr, true);
    return kExitOk;
}

int cmd_offline_host_restart(const GlobalOptions &opts, const std::string &target) {
    if (is_protected_package(target)) {
        print_envelope(
            opts,
            false,
            kExitDenied,
            "offline",
            "text",
            "",
            false,
            "Policy denied (-403): force-stopping protected package '" + target + "' is forbidden");
        return kExitDenied;
    }

    std::vector<std::string> targets;
    if (target == "regular") {
        targets = regular_restart_packages();
    } else if (is_whitelisted_restart_package(target)) {
        targets.push_back(target);
    } else {
        print_envelope(
            opts,
            false,
            kExitDenied,
            "offline",
            "text",
            "",
            false,
            "Policy denied (-403): package '" + target + "' is not in restart whitelist");
        return kExitDenied;
    }

    std::string restarted = "[";
    bool first = true;
    int failed = 0;
    for (const auto &pkg : targets) {
        if (is_protected_package(pkg)) continue;
        const ExecResult r = exec_capture("/system/bin/am", {"force-stop", pkg}, 4096);
        const bool ok = r.spawned && r.exit_code == 0;
        if (!ok) ++failed;
        if (!first) restarted += ",";
        first = false;
        restarted += "{\"package\":\"" + json_escape(pkg) + "\",\"ok\":" +
                     std::string(ok ? "true" : "false") + "}";
    }
    restarted += "]";

    const bool all_ok = (failed == 0);
    const std::string payload =
        "{\"target\":\"" + json_escape(target) + "\",\"failed\":" +
        std::to_string(failed) + ",\"results\":" + restarted + "}";
    print_envelope(opts, all_ok, all_ok ? kExitOk : kExitError, "offline", "json", payload, true);
    return all_ok ? kExitOk : kExitError;
}

int cmd_offline_circuit_list(const GlobalOptions &opts) {
    const auto entries = collect_all_host_statuses();
    std::string arr = "[";
    bool first = true;
    bool any_broken = false;
    for (const auto &e : entries) {
        if (e.circuit_broken) any_broken = true;
        if (!first) arr += ",";
        first = false;
        arr += "{\"package\":\"" + json_escape(e.pkg) + "\","
               "\"unitId\":\"" + json_escape(e.unit_id) + "\","
               "\"circuitBroken\":" + std::string(e.circuit_broken ? "true" : "false") + ","
               "\"slowCalls\":" + std::to_string(e.slow_calls) + ","
               "\"initCostMs\":" + std::to_string(e.init_cost_ms) + "}";
    }
    arr += "]";
    const int code = any_broken ? kExitFuseOrMismatch : kExitOk;
    print_envelope(opts, true, code, "offline", "json", arr, true);
    return code;
}

int cmd_offline_zygisk_status(const GlobalOptions &opts) {
    bool disabled = false;
    bool mismatch = false;
    const std::string payload = build_zygisk_status_json(disabled, mismatch);
    const int code = (disabled || mismatch) ? kExitFuseOrMismatch : kExitOk;
    print_envelope(opts, true, code, "offline", "json", payload, true);
    return code;
}

int cmd_offline_zygisk_set_disabled(const GlobalOptions &opts, bool disable) {
    if (disable) {
        const std::string marker =
            "disabled_by=hectl\nts=" + std::to_string(core::realtime_ms()) + "\n";
        if (!core::write_atomic_file(
                core::kSystemConfigDir,
                core::kZygiskDisablePath,
                "zygisk_disable",
                marker.c_str(),
                marker.size(),
                0644,
                0755)) {
            print_envelope(opts, false, kExitDenied, "offline", "text", "", false,
                           "Failed to create zygisk_disable (root permission required)");
            return kExitDenied;
        }
    } else {
        if (core::file_exists(core::kZygiskDisablePath) &&
            unlink(core::kZygiskDisablePath) != 0) {
            print_envelope(opts, false, kExitDenied, "offline", "text", "", false,
                           "Failed to remove zygisk_disable (root permission required)");
            return kExitDenied;
        }
    }

    const std::string payload =
        "{\"disabled\":" + std::string(disable ? "true" : "false") +
        ",\"disableFile\":\"" + std::string(core::kZygiskDisablePath) +
        "\",\"hint\":\"Reboot or restart target processes to apply Zygisk state\"}";
    print_envelope(opts, true, kExitOk, "offline", "json", payload, true);
    return kExitOk;
}

int cmd_offline_diag_bundle(const GlobalOptions &opts,
                            const std::string &format,
                            const std::string &out_path) {
    bool zygisk_disabled = false;
    bool version_mismatch = false;
    const std::string zygisk_json = build_zygisk_status_json(zygisk_disabled, version_mismatch);
    const std::string sys_cfg = redact_string(read_file_string(core::kSystemHookConfigPath, 64 * 1024));
    const auto entries = collect_all_host_statuses();

    std::string bundle;
    if (format == "md" || format == "markdown") {
        bundle += "# HyperEnhanced Offline Diagnostics Bundle\n\n";
        bundle += "- collectedAtMs: " + std::to_string(core::realtime_ms()) + "\n";
        bundle += "- androidRelease: " + get_system_prop("ro.build.version.release") + "\n";
        bundle += "- androidSdk: " + get_system_prop("ro.build.version.sdk") + "\n";
        bundle += "- cliVersion: " + std::string(core::kModuleVersion) + "\n";
        bundle += "- zygiskDisabled: " + std::string(zygisk_disabled ? "true" : "false") + "\n\n";
        bundle += "## Zygisk Backend\n```json\n" + zygisk_json + "\n```\n\n";
        bundle += "## Status Units (" + std::to_string(entries.size()) + ")\n";
        for (const auto &e : entries) {
            bundle += "- `" + e.pkg + "/" + e.unit_id + "`: **" + e.state + "**";
            if (!e.error.empty()) bundle += " — " + e.error;
            bundle += "\n";
        }
        bundle += "\n## Redacted System Config\n```json\n" +
                  (sys_cfg.empty() ? std::string("{}") : sys_cfg) + "\n```\n";
    } else {
        bundle += "{";
        bundle += "\"mode\":\"offline\",";
        bundle += "\"collectedAtMs\":" + std::to_string(core::realtime_ms()) + ",";
        bundle += "\"environment\":{";
        bundle += "\"androidRelease\":\"" + json_escape(get_system_prop("ro.build.version.release")) + "\",";
        bundle += "\"androidSdk\":\"" + json_escape(get_system_prop("ro.build.version.sdk")) + "\",";
        bundle += "\"cliVersion\":\"" + std::string(core::kModuleVersion) + "\"";
        bundle += "},";
        bundle += "\"zygisk\":" + zygisk_json + ",";
        bundle += "\"units\":[";
        for (size_t i = 0; i < entries.size(); ++i) {
            const auto &e = entries[i];
            if (i > 0) bundle += ",";
            bundle += "{\"package\":\"" + json_escape(e.pkg) + "\","
                      "\"unitId\":\"" + json_escape(e.unit_id) + "\","
                      "\"state\":\"" + json_escape(e.state) + "\","
                      "\"ok\":" + std::string(e.ok ? "true" : "false") + ","
                      "\"ts\":" + std::to_string(e.ts) + ","
                      "\"error\":\"" + json_escape(e.error) + "\"}";
        }
        bundle += "],";
        bundle += "\"config\":" + (sys_cfg.empty() ? std::string("null") : sys_cfg);
        bundle += "}";
    }

    if (!out_path.empty()) {
        std::string err;
        if (!write_output_file(out_path, bundle, err)) {
            print_envelope(opts, false, kExitError, "offline", "text", "", false, err);
            return kExitError;
        }
        const std::string meta =
            "{\"outputPath\":\"" + json_escape(redact_string(out_path)) +
            "\",\"format\":\"" + json_escape(format) +
            "\",\"bytes\":" + std::to_string(bundle.size()) + "}";
        print_envelope(opts, true, kExitOk, "offline", "json", meta, true);
        return kExitOk;
    }

    const bool is_json_fmt = (format != "md" && format != "markdown");
    print_envelope(opts, true, kExitOk, "offline", is_json_fmt ? "json" : "markdown",
                   bundle, is_json_fmt);
    return kExitOk;
}

}  // namespace he::cli
