/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Minimal config-file-backed runtime glue for HyperEnhanced Home predictive back fix.
 * Replaces XiaomiHelper's WindowManagerService Binder bridge with direct CE/DE JSON
 * polling so no system_server hook or reboot is required and toggles hot-reload.
 *
 * Core ELF resolver, page guard, and ShadowHook single-instruction patch adapted from
 * XiaomiHelper / Hyper Helper (https://github.com/HowieHChen/XiaomiHelper).
 * Copyright (C) 2026 HowieHChen, howie.dev@outlook.com
 * Modified for HyperEnhanced (2026-12-25).
 */
#include "targets/miuihome/home_runtime.h"
#include "targets/miuihome/home_image.h"
#include "targets/miuihome/gesture/predictive_back_progress.h"
#include "core/clock.h"
#include "core/hyos_runtime.h"
#include "core/log.h"
#include <algorithm>
#include <atomic>
#include <cctype>
#include <cerrno>
#include <chrono>
#include <climits>
#include <condition_variable>
#include <cstdio>
#include <cstring>
#include <ctime>
#include <fcntl.h>
#include <mutex>
#include <pthread.h>
#include <sys/stat.h>
#include <unistd.h>

namespace mihelper {
    namespace {
        constexpr const char *kTag = "HyperEnhancedHome";
        constexpr const char *kConfigPaths[] = {
            "/data/user_de/0/com.miui.home/files/hyper_enhanced_hook_config.json",
            "/data/data/com.miui.home/files/hyper_enhanced_hook_config.json",
        };
        constexpr const char *kStatusTargets[][2] = {
            {"/data/user_de/0/com.miui.home/files",
             "/data/user_de/0/com.miui.home/files/hyper_enhanced_hook_status.json"},
            {"/data/data/com.miui.home/files",
             "/data/data/com.miui.home/files/hyper_enhanced_hook_status.json"},
        };
        constexpr uint64_t kLeaseNs = 3'000'000'000ULL;
        constexpr uint64_t kLogWindowNs = 10'000'000'000ULL;
        constexpr auto kNormalTick = std::chrono::milliseconds(750);
        constexpr auto kRetryTick = std::chrono::milliseconds(200);
        constexpr unsigned kMaxResolveAttempts = 5;
        constexpr int kDefaultDistanceDp = 280;
        constexpr int kMinDistanceDp = 120;
        constexpr int kMaxDistanceDp = 412;
        constexpr int kDefaultCurvePercent = 180;
        constexpr int kMinCurvePercent = 100;
        constexpr int kMaxCurvePercent = 300;

        const NativeApiEntries *backend = nullptr;
        std::atomic<pid_t> worker_pid{0};
        std::mutex library_mutex;
        std::condition_variable library_changed;
        bool home_library_loaded = false;

        struct HomeConfig {
            bool global_enabled = true;
            bool master_enabled = true;
            bool fix_predictive_back = true;
            int predictive_back_distance_dp = kDefaultDistanceDp;
            int predictive_back_curve_percent = kDefaultCurvePercent;

            bool effective() const {
                return global_enabled && master_enabled && fix_predictive_back;
            }
        };

        struct ConfigCache {
            const char *path = nullptr;
            int64_t mtime_sec = -1;
            int64_t mtime_nsec = -1;
            int64_t size = -1;
            HomeConfig config{};
        };

        void wait_for_tick(std::chrono::milliseconds interval) {
            std::unique_lock lock(library_mutex);
            library_changed.wait_for(lock, interval, [] { return home_library_loaded; });
            home_library_loaded = false;
        }

        bool launcher_process() {
            if (!is_hyos_spawner_process()) return false;
            char process[128]{};
            return read_process_name(process, sizeof(process)) &&
                   std::strcmp(process, "com.miui.home") == 0;
        }

        bool parse_json_bool(const char *json, size_t len, const char *key, bool fallback) {
            const size_t key_len = std::strlen(key);
            if (len < key_len + 4) return fallback;
            for (size_t i = 0; i + key_len + 2 <= len; ++i) {
                if (json[i] != '"') continue;
                if (i + 1 + key_len + 1 > len) break;
                if (std::memcmp(json + i + 1, key, key_len) != 0) continue;
                if (json[i + 1 + key_len] != '"') continue;
                size_t pos = i + 1 + key_len + 1;
                while (pos < len && std::isspace(static_cast<unsigned char>(json[pos]))) ++pos;
                if (pos >= len || json[pos] != ':') continue;
                ++pos;
                while (pos < len && std::isspace(static_cast<unsigned char>(json[pos]))) ++pos;
                if (pos + 4 <= len && std::memcmp(json + pos, "true", 4) == 0) {
                    const char after = pos + 4 < len ? json[pos + 4] : '\0';
                    if (after == '\0' || after == ',' || after == '}' ||
                        std::isspace(static_cast<unsigned char>(after))) {
                        return true;
                    }
                }
                if (pos + 5 <= len && std::memcmp(json + pos, "false", 5) == 0) {
                    const char after = pos + 5 < len ? json[pos + 5] : '\0';
                    if (after == '\0' || after == ',' || after == '}' ||
                        std::isspace(static_cast<unsigned char>(after))) {
                        return false;
                    }
                }
            }
            return fallback;
        }

        int parse_json_int(const char *json, size_t len, const char *key, int fallback) {
            const size_t key_len = std::strlen(key);
            if (len < key_len + 3) return fallback;
            for (size_t i = 0; i + key_len + 2 <= len; ++i) {
                if (json[i] != '"') continue;
                if (i + 1 + key_len + 1 > len) break;
                if (std::memcmp(json + i + 1, key, key_len) != 0) continue;
                if (json[i + 1 + key_len] != '"') continue;
                size_t pos = i + 1 + key_len + 1;
                while (pos < len && std::isspace(static_cast<unsigned char>(json[pos]))) ++pos;
                if (pos >= len || json[pos] != ':') continue;
                ++pos;
                while (pos < len && std::isspace(static_cast<unsigned char>(json[pos]))) ++pos;
                if (pos >= len) continue;
                bool negative = false;
                if (json[pos] == '-') {
                    negative = true;
                    ++pos;
                }
                if (pos >= len || !std::isdigit(static_cast<unsigned char>(json[pos]))) continue;
                int64_t value = 0;
                bool overflow = false;
                while (pos < len && std::isdigit(static_cast<unsigned char>(json[pos]))) {
                    const int digit = json[pos] - '0';
                    if (value > (static_cast<int64_t>(INT_MAX) - digit) / 10) {
                        overflow = true;
                    } else {
                        value = value * 10 + digit;
                    }
                    ++pos;
                }
                const char after = pos < len ? json[pos] : '\0';
                if (!overflow &&
                    (after == '\0' || after == ',' || after == '}' ||
                     std::isspace(static_cast<unsigned char>(after)))) {
                    return static_cast<int>(negative ? -value : value);
                }
            }
            return fallback;
        }

        HomeConfig load_home_config(ConfigCache &cache) {
            for (const char *path : kConfigPaths) {
                struct stat st{};
                if (stat(path, &st) != 0) continue;
                if (cache.path == path &&
                    cache.mtime_sec == static_cast<int64_t>(st.st_mtim.tv_sec) &&
                    cache.mtime_nsec == static_cast<int64_t>(st.st_mtim.tv_nsec) &&
                    cache.size == static_cast<int64_t>(st.st_size)) {
                    return cache.config;
                }
                if (st.st_size <= 0 || st.st_size > 65536) {
                    cache.path = path;
                    cache.mtime_sec = static_cast<int64_t>(st.st_mtim.tv_sec);
                    cache.mtime_nsec = static_cast<int64_t>(st.st_mtim.tv_nsec);
                    cache.size = static_cast<int64_t>(st.st_size);
                    cache.config = {};
                    return cache.config;
                }
                FILE *f = std::fopen(path, "re");
                if (!f) continue;
                char buffer[65537]{};
                const size_t n = std::fread(buffer, 1, static_cast<size_t>(st.st_size), f);
                std::fclose(f);
                buffer[n] = '\0';
                HomeConfig cfg{};
                if (n >= 2 && buffer[0] == '{') {
                    cfg.global_enabled = parse_json_bool(buffer, n, "globalEnabled", true);
                    cfg.master_enabled = parse_json_bool(buffer, n, "miuiHomeMasterEnabled", true);
                    cfg.fix_predictive_back =
                        parse_json_bool(buffer, n, "miuiHomeFixPredictiveBack", true);
                    cfg.predictive_back_distance_dp = std::clamp(
                        parse_json_int(buffer, n, "miuiHomePredictiveBackDistanceDp", kDefaultDistanceDp),
                        kMinDistanceDp,
                        kMaxDistanceDp);
                    cfg.predictive_back_curve_percent = std::clamp(
                        parse_json_int(buffer, n, "miuiHomePredictiveBackCurvePercent", kDefaultCurvePercent),
                        kMinCurvePercent,
                        kMaxCurvePercent);
                }
                cache.path = path;
                cache.mtime_sec = static_cast<int64_t>(st.st_mtim.tv_sec);
                cache.mtime_nsec = static_cast<int64_t>(st.st_mtim.tv_nsec);
                cache.size = static_cast<int64_t>(st.st_size);
                cache.config = cfg;
                return cfg;
            }
            cache = {};
            return {};
        }

        int64_t realtime_ms() {
            struct timespec ts{};
            if (clock_gettime(CLOCK_REALTIME, &ts) != 0) return 0;
            return static_cast<int64_t>(ts.tv_sec) * 1000LL +
                   static_cast<int64_t>(ts.tv_nsec) / 1000000LL;
        }

        void append_json_escaped(char *out, size_t cap, size_t &pos, const char *src) {
            if (!src) return;
            for (const char *p = src; *p && pos + 2 < cap; ++p) {
                const unsigned char ch = static_cast<unsigned char>(*p);
                if (ch == '"' || ch == '\\') {
                    if (pos + 3 >= cap) break;
                    out[pos++] = '\\';
                    out[pos++] = static_cast<char>(ch);
                } else if (ch < 0x20) {
                    out[pos++] = ' ';
                } else {
                    out[pos++] = static_cast<char>(ch);
                }
            }
        }

        struct StatusRecord {
            bool valid = false;
            bool ok = true;
            char error[192]{};
        };

        bool write_status_file(const char *dir, const char *path, const char *json, size_t len) {
            if (mkdir(dir, 0700) != 0 && errno != EEXIST) {
                return false;
            }
            char tmp_path[192]{};
            std::snprintf(
                tmp_path,
                sizeof(tmp_path),
                "%s/hyper_enhanced_hook_status.json.%d.tmp",
                dir,
                static_cast<int>(getpid()));
            const int fd = open(tmp_path, O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC, 0600);
            if (fd < 0) return false;
            size_t written = 0;
            while (written < len) {
                const ssize_t n = write(fd, json + written, len - written);
                if (n < 0) {
                    if (errno == EINTR) continue;
                    break;
                }
                written += static_cast<size_t>(n);
            }
            close(fd);
            if (written == len && rename(tmp_path, path) == 0) {
                return true;
            }
            unlink(tmp_path);
            return false;
        }

        void write_status_if_changed(StatusRecord &last, bool ok, const char *error) {
            const char *err_str = error ? error : "";
            if (last.valid && last.ok == ok && std::strncmp(last.error, err_str, sizeof(last.error) - 1) == 0) {
                return;
            }
            char json[512]{};
            size_t pos = 0;
            const int header = std::snprintf(
                json,
                sizeof(json),
                "{\"ok\":%s,\"partial\":false,\"ts\":%lld",
                ok ? "true" : "false",
                static_cast<long long>(realtime_ms()));
            if (header <= 0 || static_cast<size_t>(header) >= sizeof(json)) return;
            pos = static_cast<size_t>(header);
            if (!ok && err_str[0] != '\0' && pos + 16 < sizeof(json)) {
                static constexpr const char kErrPrefix[] = ",\"error\":\"";
                std::memcpy(json + pos, kErrPrefix, sizeof(kErrPrefix) - 1);
                pos += sizeof(kErrPrefix) - 1;
                append_json_escaped(json, sizeof(json), pos, err_str);
                if (pos + 2 < sizeof(json)) json[pos++] = '"';
            }
            if (pos + 2 >= sizeof(json)) return;
            json[pos++] = '}';
            json[pos] = '\0';

            for (const auto &target : kStatusTargets) {
                if (write_status_file(target[0], target[1], json, pos)) {
                    last.valid = true;
                    last.ok = ok;
                    std::strncpy(last.error, err_str, sizeof(last.error) - 1);
                    last.error[sizeof(last.error) - 1] = '\0';
                    return;
                }
            }
        }

        void *run(void *) {
            ConfigCache cache{};
            StatusRecord last_status{};
            Image image{};
            bool checked = false;
            bool admitted = false;
            bool installed = false;
            unsigned resolve_attempts = 0;
            const char *last_reason = nullptr;
            const char *last_install_error = nullptr;
            uint64_t revision = 0;
            uint32_t last_width = 0;
            float last_density = 0.0f;
            int last_distance_dp = 0;
            int last_curve_percent = 0;

            const uint64_t boot_now = monotonic_ns();
            if (boot_now) {
                configure_native_logging(true, boot_now + kLogWindowNs);
            }
            __android_log_print(ANDROID_LOG_INFO, kTag, "Home predictive back worker started (hyos_spawner)");

            for (;;) {
                const uint64_t now = monotonic_ns();
                const HomeConfig cfg = load_home_config(cache);
                if (!cfg.effective()) {
                    disable_predictive_back();
                    write_status_if_changed(last_status, true, nullptr);
                    wait_for_tick(kNormalTick);
                    continue;
                }

                if (!checked) {
                    if (!find_launcher_image(image)) {
                        wait_for_tick(kRetryTick);
                        continue;
                    }
                    const char *reason = nullptr;
                    bool retryable = false;
                    admitted = prepare_predictive_back(image, reason, retryable);
                    if (admitted) {
                        checked = true;
                        last_reason = nullptr;
                    } else {
                        ++resolve_attempts;
                        last_reason = reason ? reason : "predictive resolver rejected";
                        checked = !retryable || resolve_attempts >= kMaxResolveAttempts;
                        __android_log_print(
                            ANDROID_LOG_WARN,
                            kTag,
                            "PredictiveBack resolve attempt %u failed (retryable=%d): %s",
                            resolve_attempts,
                            retryable ? 1 : 0,
                            last_reason);
                        if (checked) {
                            disable_predictive_back();
                            write_status_if_changed(last_status, false, last_reason);
                        }
                        wait_for_tick(checked ? kNormalTick : kRetryTick);
                        continue;
                    }
                }

                if (!admitted) {
                    disable_predictive_back();
                    write_status_if_changed(last_status, false, last_reason ? last_reason : "resolver failed");
                    wait_for_tick(kNormalTick);
                    continue;
                }

                if (!installed) {
                    const char *install_reason = nullptr;
                    installed = install_predictive_back(image, backend, install_reason);
                    if (!installed) {
                        const char *err = install_reason ? install_reason : "shadowhook_intercept_failed";
                        disable_predictive_back();
                        write_status_if_changed(last_status, false, err);
                        if (!last_install_error || std::strcmp(last_install_error, err) != 0) {
                            last_install_error = err;
                            __android_log_print(
                                ANDROID_LOG_ERROR,
                                kTag,
                                "PredictiveBack install failed: %s",
                                err);
                        }
                        wait_for_tick(kNormalTick);
                        continue;
                    }
                    last_install_error = nullptr;
                    __android_log_print(ANDROID_LOG_INFO, kTag, "PredictiveBack ShadowHook installed successfully");
                }

                uint32_t width = 0;
                float density = 0.0f;
                if (predictive_back_metrics(image, width, density) && width > 0 && density > 0.0f) {
                    if (width != last_width || density != last_density ||
                        cfg.predictive_back_distance_dp != last_distance_dp ||
                        cfg.predictive_back_curve_percent != last_curve_percent) {
                        last_width = width;
                        last_density = density;
                        last_distance_dp = cfg.predictive_back_distance_dp;
                        last_curve_percent = cfg.predictive_back_curve_percent;
                        __android_log_print(
                            ANDROID_LOG_INFO,
                            kTag,
                            "PredictiveBack active: width=%u density=%.2f distance_dp=%d curve=%.2f",
                            width,
                            density,
                            last_distance_dp,
                            static_cast<double>(last_curve_percent) / 100.0);
                    }
                    const uint64_t lease_now = now ? now : monotonic_ns();
                    update_predictive_back(
                        true,
                        width,
                        density,
                        static_cast<float>(cfg.predictive_back_distance_dp),
                        static_cast<float>(cfg.predictive_back_curve_percent) / 100.0f,
                        1ULL,
                        ++revision,
                        lease_now + kLeaseNs);
                    write_status_if_changed(last_status, true, nullptr);
                } else {
                    // Runtime DisplayMetrics may not be ready immediately after spawn.
                    write_status_if_changed(last_status, true, nullptr);
                    wait_for_tick(kRetryTick);
                    continue;
                }
                wait_for_tick(kNormalTick);
            }
            return nullptr;
        }
    }

    void notify_home_library_loaded(const char *name) {
        if (!name || !std::strstr(name, "libapp_launcher.so")) return;
        {
            std::lock_guard lock(library_mutex);
            home_library_loaded = true;
        }
        library_changed.notify_all();
    }

    void start_home_runtime(const NativeApiEntries *api) {
        if (!api || !launcher_process()) return;
        backend = api;
        const pid_t self = getpid();
        pid_t expected = 0;
        if (!worker_pid.compare_exchange_strong(expected, self, std::memory_order_acq_rel)) {
            return;
        }
        pthread_attr_t attr{};
        pthread_attr_init(&attr);
        pthread_attr_setdetachstate(&attr, PTHREAD_CREATE_DETACHED);
        pthread_t thread{};
        if (pthread_create(&thread, &attr, run, nullptr) != 0) {
            worker_pid.store(0, std::memory_order_release);
        }
        pthread_attr_destroy(&attr);
    }
}
