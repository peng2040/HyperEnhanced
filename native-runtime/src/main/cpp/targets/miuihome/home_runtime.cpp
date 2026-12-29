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
#include "home_runtime.h"
#include "home_image.h"
#include "gesture/predictive_back_progress.h"
#include "clock.h"
#include "log.h"
#include "native_config_store.h"
#include "native_status_writer.h"
#include <algorithm>
#include <atomic>
#include <chrono>
#include <condition_variable>
#include <cstring>
#include <mutex>
#include <pthread.h>
#include <unistd.h>

namespace mihelper {
    namespace {
        constexpr const char *kTag = "HyperEnhancedHome";
        constexpr const char *kProcessName = "com.miui.home";
        constexpr const char *kStatusTmpPrefix = "hyper_enhanced_hook_status.json";
        constexpr const char *kConfigPaths[] = {
            "/data/user_de/0/com.miui.home/files/hyper_enhanced_hook_config.json",
            "/data/data/com.miui.home/files/hyper_enhanced_hook_config.json",
        };
        constexpr StatusTarget kStatusTargets[] = {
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

        void wait_for_tick(std::chrono::milliseconds interval) {
            std::unique_lock lock(library_mutex);
            library_changed.wait_for(lock, interval, [] { return home_library_loaded; });
            home_library_loaded = false;
        }

        bool launcher_process() {
            if (!is_hyos_spawner_process()) return false;
            char process[128]{};
            return read_process_name(process, sizeof(process)) &&
                   std::strcmp(process, kProcessName) == 0;
        }

        void parse_home_config(const char *buffer, size_t n, void *context) {
            auto &cfg = *static_cast<HomeConfig *>(context);
            cfg = {};
            if (buffer && n >= 2 && buffer[0] == '{') {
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
        }

        void *run(void *) {
            NativeConfigStore config_store(kConfigPaths, sizeof(kConfigPaths) / sizeof(kConfigPaths[0]));
            NativeStatusWriter status_writer(
                kStatusTargets,
                sizeof(kStatusTargets) / sizeof(kStatusTargets[0]),
                kStatusTmpPrefix);
            HomeConfig cfg{};
            Image image{};
            bool checked = false;
            bool admitted = false;
            bool installed = false;
            unsigned resolve_attempts = 0;
            unsigned metrics_retry_attempts = 0;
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
                if (config_store.refresh(parse_home_config, &cfg) == ConfigRefreshResult::kMissing) {
                    cfg = {};
                }
                if (!cfg.effective()) {
                    disable_predictive_back();
                    status_writer.write_if_changed(true, nullptr);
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
                            status_writer.write_if_changed(false, last_reason);
                        }
                        wait_for_tick(checked ? kNormalTick : kRetryTick);
                        continue;
                    }
                }

                if (!admitted) {
                    disable_predictive_back();
                    status_writer.write_if_changed(false, last_reason ? last_reason : "resolver failed");
                    wait_for_tick(kNormalTick);
                    continue;
                }

                if (!installed) {
                    const char *install_reason = nullptr;
                    installed = install_predictive_back(image, backend, install_reason);
                    if (!installed) {
                        const char *err = install_reason ? install_reason : "shadowhook_intercept_failed";
                        disable_predictive_back();
                        status_writer.write_if_changed(false, err);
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
                    metrics_retry_attempts = 0;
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
                    status_writer.write_if_changed(true, nullptr);
                } else {
                    // Runtime DisplayMetrics may not be ready immediately after spawn.
                    // Back off from fast retry to normal tick after repeated misses.
                    status_writer.write_if_changed(true, nullptr);
                    if (metrics_retry_attempts < 15) {
                        ++metrics_retry_attempts;
                        wait_for_tick(kRetryTick);
                    } else {
                        wait_for_tick(kNormalTick);
                    }
                    continue;
                }
                wait_for_tick(kNormalTick);
            }
            return nullptr;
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

    HyosTarget miuihome_hyos_target() {
        return HyosTarget{kProcessName, start_home_runtime, notify_home_library_loaded};
    }
}
