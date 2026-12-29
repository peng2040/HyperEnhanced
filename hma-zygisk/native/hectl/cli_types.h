/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Shared exit codes, options, and strict security whitelists for hectl CLI.
 */
#pragma once

#include <cstddef>
#include <cstdint>
#include <string>
#include <vector>

namespace he::cli {

enum ExitCode : int {
    kExitOk = 0,
    kExitError = 1,
    kExitUsage = 2,
    kExitDenied = 3,
    kExitIpcUnavailable = 4,
    kExitFuseOrMismatch = 5,
};

struct GlobalOptions {
    bool json = false;
    bool no_color = false;
    bool offline = false;
    bool show_help = false;
    bool show_version = false;
};

inline constexpr const char *kDebugProviderUri = "content://com.hyper.enhanced.debug";
inline constexpr const char *kCliSourceName = "hectl";
inline constexpr int kCliProtocolVersion = 1;

// Hard-protected packages that MUST NEVER be force-stopped (mirrors RootHardSafety).
bool is_protected_package(const std::string &pkg);

// Explicit whitelist of regular restartable host packages (mirrors HostCatalogRegistry).
const std::vector<std::string> &regular_restart_packages();
const std::vector<std::string> &all_known_host_packages();
const std::vector<std::string> &de_config_host_packages();
bool is_whitelisted_restart_package(const std::string &pkg);

// Explicit whitelist of logcat tags allowed by `hectl log host`.
const std::vector<std::string> &whitelisted_log_tags();
bool is_whitelisted_log_tag(const std::string &tag);

// Explicit whitelist of :app-ui template scenarios.
bool is_valid_ui_scenario(const std::string &name);

// Explicit validation for safe identifiers, dates, and forbidden shell commands.
bool is_forbidden_exec_verb(const std::string &verb);
bool is_valid_iso_date(const std::string &date);
bool is_valid_switch_key(const std::string &key);
bool is_valid_unit_id(const std::string &unit_id);

// JSON helper for std::string formatting.
std::string json_escape(const std::string &s);
std::string redact_string(const std::string &s);

// Emits a canonical JSON envelope or formatted text to stdout.
void print_envelope(const GlobalOptions &opts,
                    bool ok,
                    int code,
                    const std::string &mode,
                    const std::string &format,
                    const std::string &payload_json_or_text,
                    bool payload_is_raw_json,
                    const std::string &error = "");

}  // namespace he::cli
