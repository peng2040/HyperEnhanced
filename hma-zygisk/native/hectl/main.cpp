/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * HyperEnhanced CLI management tool (hectl).
 * Supports Termux, Root Shell, and adb shell with zero external runtime dependencies.
 * Dual execution planes:
 *   1. Online IPC via DebugCommandProvider (content://com.hyper.enhanced.debug)
 *   2. Offline emergency plane (--offline / auto-fallback for Zygisk controls)
 */
#include "atomic_io.h"
#include "cli_ipc.h"
#include "cli_offline.h"
#include "cli_types.h"
#include "clock.h"
#include "json_util.h"
#include "log.h"
#include "module_meta.h"

#include <algorithm>
#include <cctype>
#include <cerrno>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fcntl.h>
#include <string>
#include <unistd.h>
#include <vector>

namespace he::cli {

bool is_protected_package(const std::string &pkg) {
    return pkg == "system" ||
           pkg == "android" ||
           pkg == "com.android.systemui" ||
           pkg == core::kMainAppPackage ||
           pkg == core::kUiPreviewPackage;
}

const std::vector<std::string> &regular_restart_packages() {
    static const std::vector<std::string> kPkgs = {
        "com.miui.home",
        "com.android.calendar",
        "com.miui.voiceassist",
        "com.android.deskclock",
        "com.android.settings",
        "com.miui.securitycenter",
        "com.xiaomi.scanner",
        "com.android.contacts",
        "com.dragon.read",
        "com.coolapk.market",
        "tv.danmaku.bili",
        "com.apple.android.music",
        "cn.wenyu.bodian",
        "com.kugou.android",
        "com.kugou.android.lite",
        "cn.kuwo.player",
        "cn.kuwo.kwmusiccar",
        "cmccwm.mobilemusic",
        "com.miui.player",
        "com.netease.cloudmusic",
        "com.maxmpz.audioplayer",
        "com.tencent.qqmusic",
        "com.salt.music",
        "com.luna.music",
        "com.spotify.music",
    };
    return kPkgs;
}

const std::vector<std::string> &all_known_host_packages() {
    static const std::vector<std::string> kAll = [] {
        std::vector<std::string> v = {"system", "com.android.systemui"};
        const auto &reg = regular_restart_packages();
        v.insert(v.end(), reg.begin(), reg.end());
        return v;
    }();
    return kAll;
}

const std::vector<std::string> &de_config_host_packages() {
    static const std::vector<std::string> kDe = {
        "com.android.settings",
        "com.miui.securitycenter",
        "com.miui.home",
    };
    return kDe;
}

bool is_whitelisted_restart_package(const std::string &pkg) {
    if (is_protected_package(pkg)) return false;
    const auto &list = regular_restart_packages();
    return std::find(list.begin(), list.end(), pkg) != list.end();
}

const std::vector<std::string> &whitelisted_log_tags() {
    static const std::vector<std::string> kTags = {
        "HyperEnhanced",
        "RootGateway",
        "DebugAction",
        "CLI",
        "Calendar",
        "XiaoAi",
        "DeskClock",
        "Passkey",
        "Native",
        "SystemUI",
        "Zygisk",
        "CoolApk",
        "Bilibili",
        "SuperLyric",
        "Fanqie",
        "SystemTweaks",
    };
    return kTags;
}

bool is_whitelisted_log_tag(const std::string &tag) {
    const auto &list = whitelisted_log_tags();
    return std::find(list.begin(), list.end(), tag) != list.end();
}

bool is_valid_ui_scenario(const std::string &name) {
    return name == "ALL_ACTIVE" ||
           name == "PARTIAL_FAILURE" ||
           name == "GLOBAL_DISABLED" ||
           name == "MUSIC_FULL_LOAD" ||
           name == "SCHEDULE_AND_ALARMS";
}

bool is_forbidden_exec_verb(const std::string &verb) {
    return verb == "exec" || verb == "shell" || verb == "sh" ||
           verb == "su" || verb == "cmd" || verb == "eval" || verb == "raw";
}

bool is_valid_iso_date(const std::string &date) {
    if (date.size() != 10) return false;
    for (size_t i = 0; i < 10; ++i) {
        if (i == 4 || i == 7) {
            if (date[i] != '-') return false;
        } else if (!std::isdigit(static_cast<unsigned char>(date[i]))) {
            return false;
        }
    }
    return true;
}

bool is_valid_switch_key(const std::string &key) {
    return core::is_safe_identifier(key.c_str(), 96);
}

bool is_valid_unit_id(const std::string &unit_id) {
    return core::is_safe_identifier(unit_id.c_str(), 96);
}

std::string json_escape(const std::string &s) {
    std::string out;
    out.reserve(s.size() + 16);
    for (unsigned char ch : s) {
        switch (ch) {
            case '"': out += "\\\""; break;
            case '\\': out += "\\\\"; break;
            case '\n': out += "\\n"; break;
            case '\r': out += "\\r"; break;
            case '\t': out += "\\t"; break;
            default:
                if (ch < 0x20) {
                    out.push_back(' ');
                } else {
                    out.push_back(static_cast<char>(ch));
                }
                break;
        }
    }
    return out;
}

std::string redact_string(const std::string &s) {
    if (s.empty()) return s;
    std::string out(s.size() + 128, '\0');
    const size_t n = core::redact_text(s.c_str(), out.data(), out.size());
    out.resize(n);
    return out;
}

void print_envelope(const GlobalOptions &opts,
                    bool ok,
                    int code,
                    const std::string &mode,
                    const std::string &format,
                    const std::string &payload_json_or_text,
                    bool payload_is_raw_json,
                    const std::string &error) {
    const int64_t ts = core::realtime_ms();
    const bool use_color = !opts.no_color && !opts.json && isatty(STDOUT_FILENO) &&
                           (std::getenv("NO_COLOR") == nullptr);

    if (opts.json) {
        std::printf(
            "{\"ok\":%s,\"code\":%d,\"mode\":\"%s\",\"format\":\"%s\",\"ts\":%lld,\"payload\":",
            ok ? "true" : "false",
            code,
            json_escape(mode).c_str(),
            json_escape(format).c_str(),
            static_cast<long long>(ts));
        if (payload_is_raw_json && !payload_json_or_text.empty()) {
            std::fwrite(payload_json_or_text.data(), 1, payload_json_or_text.size(), stdout);
        } else if (payload_json_or_text.empty()) {
            std::fputs("null", stdout);
        } else {
            std::printf("\"%s\"", json_escape(payload_json_or_text).c_str());
        }
        if (!error.empty()) {
            std::printf(",\"error\":\"%s\"", json_escape(error).c_str());
        } else {
            std::fputs(",\"error\":\"\"", stdout);
        }
        std::fputs("}\n", stdout);
        return;
    }

    if (!error.empty()) {
        if (use_color) {
            std::fprintf(stderr, "\033[31merror[%d]:\033[0m %s\n", code, error.c_str());
        } else {
            std::fprintf(stderr, "error[%d]: %s\n", code, error.c_str());
        }
    }
    if (!payload_json_or_text.empty()) {
        std::fwrite(payload_json_or_text.data(), 1, payload_json_or_text.size(), stdout);
        if (payload_json_or_text.back() != '\n') std::fputc('\n', stdout);
    }
}

}  // namespace he::cli

namespace {

using namespace he::cli;

void print_help() {
    std::fputs(
        "hectl - HyperEnhanced CLI Management Tool\n"
        "\n"
        "Usage:\n"
        "  hectl [global-options] <command> [subcommand] [args...]\n"
        "\n"
        "Global Options:\n"
        "  --json              Machine-readable JSON output\n"
        "  --no-color          Disable ANSI colors\n"
        "  --offline           Use offline emergency plane (no main App IPC)\n"
        "  -h, --help          Show this help message\n"
        "  -V, --version       Show version and protocol info\n"
        "\n"
        "Commands:\n"
        "  health|status [pkg|unit]                          Overview of environment and unit health\n"
        "  log main [--level V|D|I|W|E] [--tag T] [-n N]     Query main-process RingLogBuffer\n"
        "  log host [--follow|-f] [--tag T] [-n N]           Read/follow whitelisted host logcat\n"
        "  log level <0-3> [--host-verbose 30m|2h|off]       Configure dual-side log levels\n"
        "  audit [--denied-only] [-n N]                      Query RootGateway audit records\n"
        "  config dump|diff|sync [pkg|all]                   Inspect, diff, or push host configs\n"
        "  config export <path> | import <path>              Export/import redacted JSON config\n"
        "  switch list | get <key> | set <key> <bool>        Manage module switches\n"
        "  host list | restart <pkg|regular>                 List hosts or safely restart whitelisted host\n"
        "  dexkit status | clear <pkg|all>                   Inspect or clear DexKit cache buckets\n"
        "  circuit list | reset <unitId>                     Inspect or reset circuit breakers\n"
        "  zygisk status | enable | disable                  Inspect Zygisk backend or toggle emergency fuse\n"
        "  diag bundle [--format json|md] [-o <path>]        Generate redacted diagnostics bundle\n"
        "  xiaoai trace                                      Show recent XiaoAi music routing trace\n"
        "  reminder dry-run [--date YYYY-MM-DD]              Preview schedule alarm/countdown plan\n"
        "  ui open <route> [--tag <tag>]                     Open developer page in main App\n"
        "  ui scenario <name>                                Switch :app-ui template preset scenario\n"
        "\n"
        "Exit Codes:\n"
        "  0 OK | 1 Error | 2 Usage | 3 Denied(-403) | 4 IPC unavailable | 5 Fuse/Version mismatch\n",
        stdout);
}

int dispatch_online_or_hint(const GlobalOptions &opts,
                            const std::string &method,
                            const std::string &arg,
                            const std::vector<IpcExtra> &extras,
                            bool offline_capable,
                            const std::string &write_to_file = "") {
    const IpcResponse resp = call_debug_provider(method, arg, extras);
    if (!resp.ipc_reachable) {
        std::string msg = resp.error;
        if (offline_capable && resp.code == kExitIpcUnavailable) {
            msg += " (hint: retry with --offline)";
        }
        print_envelope(opts, false, resp.code, "online", "text", "", false, msg);
        return resp.code;
    }

    const int exit_code = map_provider_code_to_exit(resp.ok, resp.code);
    const std::string safe_payload = redact_string(resp.payload);

    if (resp.ok && !write_to_file.empty()) {
        const int fd = open(write_to_file.c_str(), O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC, 0644);
        if (fd < 0) {
            print_envelope(opts, false, kExitError, "online", "text", "", false,
                           "Failed to write output file: " + std::string(std::strerror(errno)));
            return kExitError;
        }
        size_t written = 0;
        while (written < safe_payload.size()) {
            const ssize_t w = write(fd, safe_payload.data() + written, safe_payload.size() - written);
            if (w < 0) {
                if (errno == EINTR) continue;
                close(fd);
                print_envelope(opts, false, kExitError, "online", "text", "", false,
                               "Write error while saving output file");
                return kExitError;
            }
            written += static_cast<size_t>(w);
        }
        close(fd);
        const std::string meta =
            "{\"outputPath\":\"" + json_escape(redact_string(write_to_file)) +
            "\",\"bytes\":" + std::to_string(safe_payload.size()) + "}";
        print_envelope(opts, true, kExitOk, "online", "json", meta, true);
        return kExitOk;
    }

    const bool raw_json = (resp.format == "json") && !safe_payload.empty() &&
                          (safe_payload.front() == '{' || safe_payload.front() == '[');
    print_envelope(opts, resp.ok, exit_code, "online", resp.format,
                   safe_payload, raw_json, redact_string(resp.error));
    return exit_code;
}

bool parse_positive_int(const std::string &s, int &out, int max_val) {
    if (s.empty()) return false;
    for (char ch : s) {
        if (!std::isdigit(static_cast<unsigned char>(ch))) return false;
    }
    const long v = std::strtol(s.c_str(), nullptr, 10);
    if (v <= 0 || v > max_val) return false;
    out = static_cast<int>(v);
    return true;
}

}  // namespace

int main(int argc, char **argv) {
    GlobalOptions opts{};
    std::vector<std::string> pos;
    pos.reserve(static_cast<size_t>(argc));

    for (int i = 1; i < argc; ++i) {
        const std::string a = argv[i];
        if (a == "--json") {
            opts.json = true;
        } else if (a == "--no-color") {
            opts.no_color = true;
        } else if (a == "--offline") {
            opts.offline = true;
        } else if (a == "-h" || a == "--help") {
            opts.show_help = true;
        } else if (a == "-V" || a == "--version") {
            opts.show_version = true;
        } else {
            pos.push_back(a);
        }
    }

    if (opts.show_version) {
        const std::string ver_json =
            std::string("{\"tool\":\"hectl\",\"moduleId\":\"") + he::core::kModuleId +
            "\",\"version\":\"" + he::core::kModuleVersion +
            "\",\"versionCode\":" + std::to_string(he::core::kVersionCode) +
            ",\"channel\":\"" + he::core::kBuildChannel +
            "\",\"zygiskApiVersion\":" + std::to_string(he::core::kZygiskApiVersion) +
            ",\"ipcProtocolVersion\":" + std::to_string(kCliProtocolVersion) + "}";
        if (opts.json) {
            print_envelope(opts, true, kExitOk, "local", "json", ver_json, true);
        } else {
            std::printf("hectl %s (code=%d channel=%s zygisk-api=v%d ipc=v%d)\n",
                        he::core::kModuleVersion,
                        static_cast<int>(he::core::kVersionCode),
                        he::core::kBuildChannel,
                        static_cast<int>(he::core::kZygiskApiVersion),
                        kCliProtocolVersion);
        }
        return kExitOk;
    }

    if (opts.show_help || pos.empty()) {
        print_help();
        return pos.empty() && !opts.show_help ? kExitUsage : kExitOk;
    }

    const std::string &cmd = pos[0];
    if (is_forbidden_exec_verb(cmd)) {
        print_envelope(opts, false, kExitDenied, "local", "text", "", false,
                       "Policy denied (-403): arbitrary shell execution is strictly forbidden");
        return kExitDenied;
    }

    // 1. health / status
    if (cmd == "health" || cmd == "status") {
        const std::string target = (pos.size() >= 2) ? pos[1] : "";
        if (!target.empty() && !he::core::is_safe_identifier(target.c_str(), 128)) {
            print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                           "Invalid health target: " + target);
            return kExitUsage;
        }
        if (opts.offline) {
            return cmd_offline_health(opts, target);
        }
        std::vector<IpcExtra> extras;
        if (!target.empty()) extras.push_back({"target", 's', target});
        return dispatch_online_or_hint(opts, "health", target, extras, true);
    }

    // 2. log
    if (cmd == "log") {
        if (pos.size() < 2) {
            print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                           "Usage: hectl log <main|host|level> ...");
            return kExitUsage;
        }
        const std::string &sub = pos[1];
        if (sub == "main") {
            if (opts.offline) {
                print_envelope(opts, false, kExitIpcUnavailable, "offline", "text", "", false,
                               "log main requires online main App RingLogBuffer");
                return kExitIpcUnavailable;
            }
            std::string level;
            std::string tag;
            int limit = 80;
            for (size_t i = 2; i < pos.size(); ++i) {
                if (pos[i] == "--level" && i + 1 < pos.size()) {
                    level = pos[++i];
                } else if (pos[i] == "--tag" && i + 1 < pos.size()) {
                    tag = pos[++i];
                } else if ((pos[i] == "-n" || pos[i] == "--limit") && i + 1 < pos.size()) {
                    if (!parse_positive_int(pos[++i], limit, 500)) {
                        print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                                       "Invalid -n limit (1..500)");
                        return kExitUsage;
                    }
                } else {
                    print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                                   "Unknown option for log main: " + pos[i]);
                    return kExitUsage;
                }
            }
            if (!level.empty() && level != "V" && level != "D" && level != "I" &&
                level != "W" && level != "E") {
                print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                               "Invalid --level (expected V|D|I|W|E)");
                return kExitUsage;
            }
            if (!tag.empty() && !is_whitelisted_log_tag(tag)) {
                print_envelope(opts, false, kExitDenied, "local", "text", "", false,
                               "Policy denied (-403): tag '" + tag + "' is not in whitelist");
                return kExitDenied;
            }
            std::vector<IpcExtra> extras;
            if (!level.empty()) extras.push_back({"level", 's', level});
            if (!tag.empty()) extras.push_back({"tag", 's', tag});
            extras.push_back({"limit", 'i', std::to_string(limit)});
            return dispatch_online_or_hint(opts, "log.main", "", extras, false);
        }

        if (sub == "host") {
            bool follow = false;
            std::string tag;
            int limit = 120;
            for (size_t i = 2; i < pos.size(); ++i) {
                if (pos[i] == "--follow" || pos[i] == "-f") {
                    follow = true;
                } else if (pos[i] == "--tag" && i + 1 < pos.size()) {
                    tag = pos[++i];
                } else if ((pos[i] == "-n" || pos[i] == "--limit") && i + 1 < pos.size()) {
                    if (!parse_positive_int(pos[++i], limit, 500)) {
                        print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                                       "Invalid -n limit (1..500)");
                        return kExitUsage;
                    }
                } else {
                    print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                                   "Unknown option for log host: " + pos[i]);
                    return kExitUsage;
                }
            }
            if (!tag.empty() && !is_whitelisted_log_tag(tag)) {
                print_envelope(opts, false, kExitDenied, "local", "text", "", false,
                               "Policy denied (-403): log tag '" + tag + "' is not in whitelist");
                return kExitDenied;
            }
            if (follow || opts.offline) {
                return cmd_offline_log_host(opts, follow, tag, limit);
            }
            std::vector<IpcExtra> extras;
            if (!tag.empty()) extras.push_back({"tag", 's', tag});
            extras.push_back({"limit", 'i', std::to_string(limit)});
            return dispatch_online_or_hint(opts, "log.host", "", extras, true);
        }

        if (sub == "level") {
            if (pos.size() < 3) {
                print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                               "Usage: hectl log level <0-3> [--host-verbose 30m|2h|off]");
                return kExitUsage;
            }
            const std::string &lvl = pos[2];
            if (lvl != "0" && lvl != "1" && lvl != "2" && lvl != "3") {
                print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                               "Log level must be 0..3");
                return kExitUsage;
            }
            std::string host_verbose;
            for (size_t i = 3; i < pos.size(); ++i) {
                if (pos[i] == "--host-verbose" && i + 1 < pos.size()) {
                    host_verbose = pos[++i];
                } else {
                    print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                                   "Unknown option for log level: " + pos[i]);
                    return kExitUsage;
                }
            }
            if (!host_verbose.empty() &&
                host_verbose != "30m" && host_verbose != "2h" && host_verbose != "off") {
                print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                               "--host-verbose must be 30m, 2h, or off");
                return kExitUsage;
            }
            std::vector<IpcExtra> extras = {{"level", 'i', lvl}};
            if (!host_verbose.empty()) extras.push_back({"host_verbose", 's', host_verbose});
            return dispatch_online_or_hint(opts, "log.level", lvl, extras, false);
        }

        print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                       "Unknown log subcommand: " + sub);
        return kExitUsage;
    }

    // 3. audit
    if (cmd == "audit") {
        if (opts.offline) {
            print_envelope(opts, false, kExitIpcUnavailable, "offline", "text", "", false,
                           "audit requires online main App RootGateway buffer");
            return kExitIpcUnavailable;
        }
        bool denied_only = false;
        int limit = 100;
        for (size_t i = 1; i < pos.size(); ++i) {
            if (pos[i] == "--denied-only") {
                denied_only = true;
            } else if ((pos[i] == "-n" || pos[i] == "--limit") && i + 1 < pos.size()) {
                if (!parse_positive_int(pos[++i], limit, 100)) {
                    print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                                   "Invalid -n limit (1..100)");
                    return kExitUsage;
                }
            } else {
                print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                               "Unknown option for audit: " + pos[i]);
                return kExitUsage;
            }
        }
        std::vector<IpcExtra> extras = {
            {"denied_only", 'b', denied_only ? "true" : "false"},
            {"limit", 'i', std::to_string(limit)},
        };
        return dispatch_online_or_hint(opts, "audit.list", "", extras, false);
    }

    // 4. config
    if (cmd == "config") {
        if (pos.size() < 2) {
            print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                           "Usage: hectl config <dump|diff|sync|export|import> ...");
            return kExitUsage;
        }
        const std::string &sub = pos[1];
        if (sub == "dump") {
            if (opts.offline) return cmd_offline_config_dump(opts);
            return dispatch_online_or_hint(opts, "config.dump", "", {}, true);
        }
        if (sub == "diff") {
            if (opts.offline) return cmd_offline_config_diff(opts);
            return dispatch_online_or_hint(opts, "config.diff", "", {}, true);
        }
        if (sub == "sync") {
            const std::string target = (pos.size() >= 3) ? pos[2] : "all";
            if (target != "all" && !he::core::is_safe_identifier(target.c_str(), 128)) {
                print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                               "Invalid config sync target: " + target);
                return kExitUsage;
            }
            return dispatch_online_or_hint(
                opts, "config.sync", target, {{"target", 's', target}}, false);
        }
        if (sub == "export") {
            if (pos.size() < 3) {
                print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                               "Usage: hectl config export <path>");
                return kExitUsage;
            }
            if (opts.offline) return cmd_offline_config_export(opts, pos[2]);
            return dispatch_online_or_hint(opts, "config.export", "", {}, true, pos[2]);
        }
        if (sub == "import") {
            if (pos.size() < 3) {
                print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                               "Usage: hectl config import <path>");
                return kExitUsage;
            }
            char buf[65536]{};
            size_t len = 0;
            if (!he::core::read_bounded_file(pos[2].c_str(), buf, sizeof(buf), len) || len == 0) {
                print_envelope(opts, false, kExitError, "local", "text", "", false,
                               "Cannot read config import file");
                return kExitError;
            }
            std::string json_str(buf, len);
            if (json_str.find('{') == std::string::npos || json_str.find('}') == std::string::npos) {
                print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                               "Import file does not contain a JSON object");
                return kExitUsage;
            }
            return dispatch_online_or_hint(
                opts, "config.import", "", {{"payload", 's', json_str}}, false);
        }
        print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                       "Unknown config subcommand: " + sub);
        return kExitUsage;
    }

    // 5. switch
    if (cmd == "switch") {
        if (pos.size() < 2) {
            print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                           "Usage: hectl switch <list|get|set> ...");
            return kExitUsage;
        }
        const std::string &sub = pos[1];
        if (sub == "list") {
            if (opts.offline) return cmd_offline_switch_list(opts);
            return dispatch_online_or_hint(opts, "switch.list", "", {}, true);
        }
        if (sub == "get") {
            if (pos.size() < 3 || !is_valid_switch_key(pos[2])) {
                print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                               "Usage: hectl switch get <key>");
                return kExitUsage;
            }
            if (opts.offline) return cmd_offline_switch_get(opts, pos[2]);
            return dispatch_online_or_hint(
                opts, "switch.get", pos[2], {{"key", 's', pos[2]}}, true);
        }
        if (sub == "set") {
            if (pos.size() < 4 || !is_valid_switch_key(pos[2]) ||
                (pos[3] != "true" && pos[3] != "false")) {
                print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                               "Usage: hectl switch set <key> <true|false>");
                return kExitUsage;
            }
            return dispatch_online_or_hint(
                opts,
                "switch.set",
                pos[2],
                {{"key", 's', pos[2]}, {"value", 'b', pos[3]}},
                false);
        }
        print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                       "Unknown switch subcommand: " + sub);
        return kExitUsage;
    }

    // 6. host
    if (cmd == "host") {
        if (pos.size() < 2) {
            print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                           "Usage: hectl host <list|restart> ...");
            return kExitUsage;
        }
        const std::string &sub = pos[1];
        if (sub == "list") {
            if (opts.offline) return cmd_offline_host_list(opts);
            return dispatch_online_or_hint(opts, "host.list", "", {}, true);
        }
        if (sub == "restart") {
            if (pos.size() < 3) {
                print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                               "Usage: hectl host restart <pkg|regular>");
                return kExitUsage;
            }
            const std::string &target = pos[2];
            // Hard safety guard enforced BEFORE both online IPC and offline execution.
            if (is_protected_package(target)) {
                print_envelope(
                    opts,
                    false,
                    kExitDenied,
                    "local",
                    "text",
                    "",
                    false,
                    "Policy denied (-403): force-stopping protected package '" + target + "' is forbidden");
                return kExitDenied;
            }
            if (target != "regular" && !is_whitelisted_restart_package(target)) {
                print_envelope(
                    opts,
                    false,
                    kExitDenied,
                    "local",
                    "text",
                    "",
                    false,
                    "Policy denied (-403): package '" + target + "' is not in restart whitelist");
                return kExitDenied;
            }
            if (opts.offline) return cmd_offline_host_restart(opts, target);
            return dispatch_online_or_hint(
                opts, "host.restart", target, {{"target", 's', target}}, true);
        }
        print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                       "Unknown host subcommand: " + sub);
        return kExitUsage;
    }

    // 7. dexkit
    if (cmd == "dexkit") {
        if (pos.size() < 2) {
            print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                           "Usage: hectl dexkit <status|clear <pkg|all>>");
            return kExitUsage;
        }
        const std::string &sub = pos[1];
        if (sub == "status") {
            return dispatch_online_or_hint(opts, "dexkit.status", "", {}, false);
        }
        if (sub == "clear") {
            const std::string target = (pos.size() >= 3) ? pos[2] : "all";
            if (target != "all" && !he::core::is_safe_identifier(target.c_str(), 128)) {
                print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                               "Invalid dexkit clear target: " + target);
                return kExitUsage;
            }
            return dispatch_online_or_hint(
                opts, "dexkit.clear", target, {{"target", 's', target}}, false);
        }
        print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                       "Unknown dexkit subcommand: " + sub);
        return kExitUsage;
    }

    // 8. circuit
    if (cmd == "circuit") {
        if (pos.size() < 2) {
            print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                           "Usage: hectl circuit <list|reset <unitId>>");
            return kExitUsage;
        }
        const std::string &sub = pos[1];
        if (sub == "list") {
            if (opts.offline) return cmd_offline_circuit_list(opts);
            return dispatch_online_or_hint(opts, "circuit.list", "", {}, true);
        }
        if (sub == "reset") {
            if (pos.size() < 3 || !is_valid_unit_id(pos[2])) {
                print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                               "Usage: hectl circuit reset <unitId>");
                return kExitUsage;
            }
            return dispatch_online_or_hint(
                opts, "circuit.reset", pos[2], {{"unit_id", 's', pos[2]}}, false);
        }
        print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                       "Unknown circuit subcommand: " + sub);
        return kExitUsage;
    }

    // 9. zygisk (auto-falls back to offline emergency plane if IPC is unavailable)
    if (cmd == "zygisk") {
        if (pos.size() < 2) {
            print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                           "Usage: hectl zygisk <status|enable|disable>");
            return kExitUsage;
        }
        const std::string &sub = pos[1];
        if (sub == "status") {
            if (opts.offline) return cmd_offline_zygisk_status(opts);
            const IpcResponse r = call_debug_provider("zygisk.status", "", {});
            if (!r.ipc_reachable) return cmd_offline_zygisk_status(opts);
            const int exit_code = map_provider_code_to_exit(r.ok, r.code);
            const std::string safe = redact_string(r.payload);
            const bool is_json = !safe.empty() && (safe.front() == '{' || safe.front() == '[');
            print_envelope(opts, r.ok, exit_code, "online", r.format, safe, is_json, redact_string(r.error));
            return exit_code;
        }
        if (sub == "enable" || sub == "disable") {
            const bool disable_flag = (sub == "disable");
            if (opts.offline) return cmd_offline_zygisk_set_disabled(opts, disable_flag);
            const IpcResponse r = call_debug_provider(
                disable_flag ? "zygisk.disable" : "zygisk.enable", "", {});
            if (!r.ipc_reachable) return cmd_offline_zygisk_set_disabled(opts, disable_flag);
            const int exit_code = map_provider_code_to_exit(r.ok, r.code);
            const std::string safe = redact_string(r.payload);
            const bool is_json = !safe.empty() && (safe.front() == '{' || safe.front() == '[');
            print_envelope(opts, r.ok, exit_code, "online", r.format, safe, is_json, redact_string(r.error));
            return exit_code;
        }
        print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                       "Unknown zygisk subcommand: " + sub);
        return kExitUsage;
    }

    // 10. diag
    if (cmd == "diag") {
        if (pos.size() < 2 || pos[1] != "bundle") {
            print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                           "Usage: hectl diag bundle [--format json|md] [-o <path>]");
            return kExitUsage;
        }
        std::string format = "json";
        std::string out_path;
        for (size_t i = 2; i < pos.size(); ++i) {
            if (pos[i] == "--format" && i + 1 < pos.size()) {
                format = pos[++i];
            } else if ((pos[i] == "-o" || pos[i] == "--output") && i + 1 < pos.size()) {
                out_path = pos[++i];
            } else {
                print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                               "Unknown option for diag bundle: " + pos[i]);
                return kExitUsage;
            }
        }
        if (format != "json" && format != "md" && format != "markdown") {
            print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                           "--format must be json or md");
            return kExitUsage;
        }
        if (opts.offline) {
            return cmd_offline_diag_bundle(opts, format, out_path);
        }
        return dispatch_online_or_hint(
            opts, "diag.bundle", "", {{"format", 's', format}}, true, out_path);
    }

    // 11. xiaoai
    if (cmd == "xiaoai") {
        if (pos.size() < 2 || pos[1] != "trace") {
            print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                           "Usage: hectl xiaoai trace");
            return kExitUsage;
        }
        return dispatch_online_or_hint(opts, "xiaoai.trace", "", {}, false);
    }

    // 12. reminder
    if (cmd == "reminder") {
        if (pos.size() < 2 || pos[1] != "dry-run") {
            print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                           "Usage: hectl reminder dry-run [--date YYYY-MM-DD]");
            return kExitUsage;
        }
        std::string date;
        for (size_t i = 2; i < pos.size(); ++i) {
            if (pos[i] == "--date" && i + 1 < pos.size()) {
                date = pos[++i];
            } else {
                print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                               "Unknown option for reminder dry-run: " + pos[i]);
                return kExitUsage;
            }
        }
        if (!date.empty() && !is_valid_iso_date(date)) {
            print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                           "Invalid --date format (expected YYYY-MM-DD)");
            return kExitUsage;
        }
        std::vector<IpcExtra> extras;
        if (!date.empty()) extras.push_back({"date", 's', date});
        return dispatch_online_or_hint(opts, "reminder.dry_run", date, extras, false);
    }

    // 13. ui
    if (cmd == "ui") {
        if (pos.size() < 3) {
            print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                           "Usage: hectl ui <open <route> [--tag T] | scenario <name>>");
            return kExitUsage;
        }
        const std::string &sub = pos[1];
        if (sub == "open") {
            const std::string &route = pos[2];
            if (!he::core::is_safe_identifier(route.c_str(), 64)) {
                print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                               "Invalid UI route: " + route);
                return kExitUsage;
            }
            std::string tag;
            for (size_t i = 3; i < pos.size(); ++i) {
                if (pos[i] == "--tag" && i + 1 < pos.size()) {
                    tag = pos[++i];
                } else {
                    print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                                   "Unknown option for ui open: " + pos[i]);
                    return kExitUsage;
                }
            }
            if (!tag.empty() && !is_whitelisted_log_tag(tag)) {
                print_envelope(opts, false, kExitDenied, "local", "text", "", false,
                               "Policy denied (-403): tag '" + tag + "' is not in whitelist");
                return kExitDenied;
            }
            std::vector<IpcExtra> extras = {{"route", 's', route}};
            if (!tag.empty()) extras.push_back({"tag", 's', tag});
            return dispatch_online_or_hint(opts, "ui.open", route, extras, false);
        }
        if (sub == "scenario") {
            const std::string &scenario = pos[2];
            if (!is_valid_ui_scenario(scenario)) {
                print_envelope(
                    opts,
                    false,
                    kExitUsage,
                    "local",
                    "text",
                    "",
                    false,
                    "Invalid scenario (expected ALL_ACTIVE|PARTIAL_FAILURE|GLOBAL_DISABLED|MUSIC_FULL_LOAD|SCHEDULE_AND_ALARMS)");
                return kExitUsage;
            }
            return dispatch_online_or_hint(
                opts, "ui.scenario", scenario, {{"scenario", 's', scenario}}, false);
        }
        print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                       "Unknown ui subcommand: " + sub);
        return kExitUsage;
    }

    print_envelope(opts, false, kExitUsage, "local", "text", "", false,
                   "Unknown command: " + cmd + " (run 'hectl --help')");
    return kExitUsage;
}
