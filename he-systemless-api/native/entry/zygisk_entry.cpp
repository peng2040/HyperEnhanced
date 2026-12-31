/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * HyperEnhanced Zygisk API v4 entry point.
 * - Explicitly registers pluggable targets (no --whole-archive side effects).
 * - Immediately unloads via DLCLOSE_MODULE_LIBRARY for non-target processes,
 *   global-disabled state, or kill-switch (/data/system/hyper_enhanced/zygisk_disable).
 * - Fails open on any IPC or JNI anomaly to guarantee zero zygote/system_server crashes.
 */
#include "companion_protocol.h"
#include "companion_service.h"
#include "health_beacon.h"
#include "log.h"
#include "module_meta.h"
#include "target_registry.h"
#include "zygisk_api.h"

#include <cstdio>
#include <cstring>
#include <mutex>
#include <new>
#include <unistd.h>

namespace {

void ensure_targets_registered() {
    static he::core::ZygiskTarget kTargets[1]{};
    static std::once_flag once;
    std::call_once(once, [] {
        kTargets[0] = he::targets::health_beacon_target();
        he::core::register_targets(kTargets, sizeof(kTargets) / sizeof(kTargets[0]));
    });
}

bool fetch_config_via_companion(he::zygisk::Api *api, he::core::ReadConfigReply &out_cfg) {
    if (!api) return false;
    const int fd = api->connectCompanion();
    if (fd < 0) return false;
    const bool ok = he::core::companion_read_config(fd, out_cfg);
    close(fd);
    return ok;
}

void report_status_via_companion(he::zygisk::Api *api,
                                 const char *process_name,
                                 bool active,
                                 bool disabled,
                                 bool ok,
                                 const char *const *target_names,
                                 size_t target_count,
                                 const char *error_msg) {
    if (!api) return;
    const int fd = api->connectCompanion();
    if (fd < 0) return;

    he::core::WriteStatusRequest req{};
    req.active = active ? 1u : 0u;
    req.disabled = disabled ? 1u : 0u;
    req.ok = ok ? 1u : 0u;
    req.runtime_mask = he::core::kRuntimeFlagZygiskV4;
    if (process_name) {
        std::snprintf(req.source_process, sizeof(req.source_process), "%s", process_name);
    }
    const size_t clamped = (target_count <= he::core::kMaxTargetCount)
                               ? target_count
                               : he::core::kMaxTargetCount;
    req.target_count = static_cast<uint8_t>(clamped);
    for (size_t i = 0; i < clamped; ++i) {
        if (target_names[i]) {
            std::snprintf(req.targets[i], sizeof(req.targets[i]), "%s", target_names[i]);
        }
    }
    if (error_msg && error_msg[0] != '\0') {
        std::snprintf(req.error, sizeof(req.error), "%s", error_msg);
    }

    he::core::WriteStatusReply reply{};
    he::core::companion_write_status(fd, req, reply);
    close(fd);
}

class HyperZygiskModule final : public he::zygisk::ModuleBase {
public:
    void onLoad(he::zygisk::Api *api, JNIEnv *env) override {
        api_ = api;
        env_ = env;
        ensure_targets_registered();
    }

    void preAppSpecialize(he::zygisk::AppSpecializeArgs *args) override {
        if (!api_ || !env_ || !args) {
            unload_self();
            return;
        }
        if (args->is_child_zygote && *args->is_child_zygote) {
            unload_self();
            return;
        }

        char process_name[he::core::kMaxProcessNameLen]{};
        if (args->nice_name) {
            const char *utf = env_->GetStringUTFChars(args->nice_name, nullptr);
            if (utf) {
                std::snprintf(process_name, sizeof(process_name), "%s", utf);
                env_->ReleaseStringUTFChars(args->nice_name, utf);
            }
        }

        if (process_name[0] == '\0' || !he::core::any_target_matches_app(process_name)) {
            unload_self();
            return;
        }

        he::core::ReadConfigReply cfg{};
        if (!fetch_config_via_companion(api_, cfg)) {
            HE_LOGW("preAppSpecialize: companion unavailable for %s, fail-open unload", process_name);
            unload_self();
            return;
        }

        if (cfg.disabled || !cfg.global_enabled) {
            HE_LOGI("preAppSpecialize: inactive (disabled=%u global=%u) for %s, unloading",
                    static_cast<unsigned>(cfg.disabled),
                    static_cast<unsigned>(cfg.global_enabled),
                    process_name);
            report_status_via_companion(
                api_, process_name, false, cfg.disabled != 0, true, nullptr, 0, "");
            unload_self();
            return;
        }

        std::snprintf(active_process_, sizeof(active_process_), "%s", process_name);
        cached_config_ = cfg;

        size_t total_targets = 0;
        const he::core::ZygiskTarget *targets = he::core::registered_targets(total_targets);
        const char *loaded_names[he::core::kMaxTargetCount]{};
        size_t loaded_count = 0;
        bool need_post = false;
        active_target_mask_ = 0;

        const he::core::TargetContext ctx{
            .api = api_,
            .env = env_,
            .process_name = active_process_,
            .is_system_server = false,
            .config = cfg,
        };

        for (size_t i = 0; i < total_targets && i < he::core::kMaxTargetCount; ++i) {
            const auto &t = targets[i];
            if (!t.matches_app || !t.matches_app(active_process_)) continue;
            const bool activated = t.on_pre_app ? t.on_pre_app(ctx) : true;
            if (activated) {
                active_target_mask_ |= (1u << i);
                if (t.name && loaded_count < he::core::kMaxTargetCount) {
                    loaded_names[loaded_count++] = t.name;
                }
                if (t.needs_post_specialize) {
                    need_post = true;
                }
            }
        }

        report_status_via_companion(
            api_,
            active_process_,
            loaded_count > 0,
            false,
            loaded_count > 0,
            loaded_names,
            loaded_count,
            loaded_count > 0 ? "" : "No Zygisk target activated");

        if (!need_post) {
            unload_self();
        }
    }

    void postAppSpecialize(const he::zygisk::AppSpecializeArgs *) override {
        if (!api_ || !env_ || active_target_mask_ == 0) return;

        size_t total_targets = 0;
        const he::core::ZygiskTarget *targets = he::core::registered_targets(total_targets);
        const he::core::TargetContext ctx{
            .api = api_,
            .env = env_,
            .process_name = active_process_,
            .is_system_server = false,
            .config = cached_config_,
        };
        for (size_t i = 0; i < total_targets && i < he::core::kMaxTargetCount; ++i) {
            if ((active_target_mask_ & (1u << i)) == 0) continue;
            if (targets[i].needs_post_specialize && targets[i].on_post_app) {
                targets[i].on_post_app(ctx);
            }
        }
    }

    void preServerSpecialize(he::zygisk::ServerSpecializeArgs *) override {
        if (!api_ || !env_) return;
        if (!he::core::any_target_matches_server()) return;

        he::core::ReadConfigReply cfg{};
        if (!fetch_config_via_companion(api_, cfg)) {
            HE_LOGW("preServerSpecialize: companion unavailable, fail-open skip");
            return;
        }

        if (cfg.disabled || !cfg.global_enabled) {
            HE_LOGI("preServerSpecialize: inactive (disabled=%u global=%u), skipping",
                    static_cast<unsigned>(cfg.disabled),
                    static_cast<unsigned>(cfg.global_enabled));
            report_status_via_companion(
                api_, "system_server", false, cfg.disabled != 0, true, nullptr, 0, "");
            return;
        }

        std::snprintf(active_process_, sizeof(active_process_), "%s", "system_server");
        cached_config_ = cfg;

        size_t total_targets = 0;
        const he::core::ZygiskTarget *targets = he::core::registered_targets(total_targets);
        const char *loaded_names[he::core::kMaxTargetCount]{};
        size_t loaded_count = 0;
        active_target_mask_ = 0;

        const he::core::TargetContext ctx{
            .api = api_,
            .env = env_,
            .process_name = active_process_,
            .is_system_server = true,
            .config = cfg,
        };

        for (size_t i = 0; i < total_targets && i < he::core::kMaxTargetCount; ++i) {
            const auto &t = targets[i];
            if (!t.matches_server) continue;
            const bool activated = t.on_pre_server ? t.on_pre_server(ctx) : true;
            if (activated) {
                active_target_mask_ |= (1u << i);
                if (t.name && loaded_count < he::core::kMaxTargetCount) {
                    loaded_names[loaded_count++] = t.name;
                }
            }
        }

        report_status_via_companion(
            api_,
            "system_server",
            loaded_count > 0,
            false,
            loaded_count > 0,
            loaded_names,
            loaded_count,
            loaded_count > 0 ? "" : "No server target activated");
    }

    void postServerSpecialize(const he::zygisk::ServerSpecializeArgs *) override {
        if (!api_ || !env_ || active_target_mask_ == 0) return;

        size_t total_targets = 0;
        const he::core::ZygiskTarget *targets = he::core::registered_targets(total_targets);
        const he::core::TargetContext ctx{
            .api = api_,
            .env = env_,
            .process_name = active_process_,
            .is_system_server = true,
            .config = cached_config_,
        };
        for (size_t i = 0; i < total_targets && i < he::core::kMaxTargetCount; ++i) {
            if ((active_target_mask_ & (1u << i)) == 0) continue;
            if (targets[i].needs_post_specialize && targets[i].on_post_server) {
                targets[i].on_post_server(ctx);
            }
        }
    }

private:
    void unload_self() {
        if (api_) {
            api_->setOption(he::zygisk::Option::DLCLOSE_MODULE_LIBRARY);
        }
    }

    he::zygisk::Api *api_ = nullptr;
    JNIEnv *env_ = nullptr;
    he::core::ReadConfigReply cached_config_{};
    char active_process_[he::core::kMaxProcessNameLen]{};
    uint32_t active_target_mask_ = 0;
};

// Static storage avoids heap allocation failure paths under -fno-exceptions.
alignas(HyperZygiskModule) unsigned char g_module_storage[sizeof(HyperZygiskModule)];
alignas(he::zygisk::Api) unsigned char g_api_storage[sizeof(he::zygisk::Api)];
alignas(he::zygisk::internal::module_abi) unsigned char g_abi_storage[sizeof(he::zygisk::internal::module_abi)];

}  // namespace

extern "C" [[gnu::visibility("default")]]
void zygisk_module_entry(he::zygisk::internal::api_table *table, JNIEnv *env) {
    if (!table || !table->registerModule) return;

    auto *module = new (g_module_storage) HyperZygiskModule();
    auto *api = new (g_api_storage) he::zygisk::Api{table};
    auto *abi = new (g_abi_storage) he::zygisk::internal::module_abi(module);

    if (!table->registerModule(table, abi)) {
        return;
    }
    module->onLoad(api, env);
}

extern "C" [[gnu::visibility("default")]]
void zygisk_companion_entry(int client_fd) {
    he::companion::handle_companion_client(client_fd);
}
