/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Generic Zygisk Next hyos_runtime entry library (lib/arm64-v8a/libhe_zygisk_zn.so).
 * Targets /system_ext/bin/hyos_spawner via zn_modules.txt (native-only, no ART/JNI).
 * Strictly obeys post-fork child safety inside onAppSpecialized: no threads,
 * no inherited lock dependencies, minimal stack-only operations.
 */
#include "companion_protocol.h"
#include "companion_service.h"
#include "health_beacon.h"
#include "log.h"
#include "module_meta.h"
#include "target_registry.h"
#include "zygisk_next_abi.h"

#include <cstdio>
#include <cstring>
#include <mutex>
#include <unistd.h>

namespace {

he::zn::ZnApi g_zn_api{};
void *g_self_handle = nullptr;

void ensure_hyos_targets_registered() {
    static he::core::HyosTarget kHyosTargets[1]{};
    static std::once_flag once;
    std::call_once(once, [] {
        kHyosTargets[0] = he::targets::hyos_health_beacon_target();
        he::core::register_hyos_targets(
            kHyosTargets, sizeof(kHyosTargets) / sizeof(kHyosTargets[0]));
    });
}

bool fetch_config_via_companion(he::core::ReadConfigReply &out_cfg) {
    if (!g_zn_api.connectCompanion) return false;
    const int fd = g_zn_api.connectCompanion(g_self_handle);
    if (fd < 0) return false;
    const bool ok = he::core::companion_read_config(fd, out_cfg);
    close(fd);
    return ok;
}

void report_hyos_status_via_companion(const char *process_name,
                                      bool active,
                                      bool disabled,
                                      bool ok,
                                      const char *const *target_names,
                                      size_t target_count,
                                      const char *error_msg) {
    if (!g_zn_api.connectCompanion) return;
    const int fd = g_zn_api.connectCompanion(g_self_handle);
    if (fd < 0) return;

    he::core::WriteStatusRequest req{};
    req.active = active ? 1u : 0u;
    req.disabled = disabled ? 1u : 0u;
    req.ok = ok ? 1u : 0u;
    req.runtime_mask = he::core::kRuntimeFlagHyos;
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

void on_app_specialized(const he::zn::ZnHyosAppSpecializeArgs *args) {
    if (!args || (!args->process_name && !args->package_name)) return;
    if (!he::core::any_hyos_target_matches(args->process_name, args->package_name)) {
        return;
    }

    he::core::ReadConfigReply cfg{};
    if (!fetch_config_via_companion(cfg)) {
        HE_LOGW("hyos_runtime: companion unavailable for %s, fail-open skip",
                args->package_name ? args->package_name : "unknown");
        return;
    }

    if (cfg.disabled || !cfg.global_enabled) {
        report_hyos_status_via_companion(
            args->process_name, false, cfg.disabled != 0, true, nullptr, 0, "");
        return;
    }

    size_t total_targets = 0;
    const he::core::HyosTarget *targets = he::core::registered_hyos_targets(total_targets);
    const char *loaded_names[he::core::kMaxTargetCount]{};
    size_t loaded_count = 0;

    const he::core::HyosTargetContext ctx{
        .api = &g_zn_api,
        .self_handle = g_self_handle,
        .process_name = args->process_name,
        .package_name = args->package_name,
        .se_info = args->se_info,
        .config = cfg,
    };

    for (size_t i = 0; i < total_targets && i < he::core::kMaxTargetCount; ++i) {
        const auto &t = targets[i];
        if (!t.matches_app || !t.matches_app(args->process_name, args->package_name)) continue;
        const bool activated = t.on_app_specialized ? t.on_app_specialized(ctx) : true;
        if (activated && t.name && loaded_count < he::core::kMaxTargetCount) {
            loaded_names[loaded_count++] = t.name;
        }
    }

    report_hyos_status_via_companion(
        args->process_name,
        loaded_count > 0,
        false,
        loaded_count > 0,
        loaded_names,
        loaded_count,
        loaded_count > 0 ? "" : "No hyos_runtime target activated");
}

const he::zn::ZnHyosModule kHyosModule{
    .target_api_version = he::zn::kHyosApiVersion,
    .onAppSpecialized = on_app_specialized,
};

void on_module_loaded(void *self_handle, const he::zn::ZnApi *api) {
    if (!api) return;
    g_self_handle = self_handle;
    std::memcpy(&g_zn_api, api, sizeof(g_zn_api));
    ensure_hyos_targets_registered();

    if (!g_zn_api.getRuntime) {
        HE_LOGI("hyos_runtime: getRuntime unavailable in current Zygisk Next build");
        return;
    }

    const he::zn::ZnRuntime *runtime = g_zn_api.getRuntime();
    if (!runtime || runtime->type != he::zn::ZnRuntimeType::kHyos ||
        runtime->api_version < he::zn::kHyosApiVersion || !runtime->registerModule) {
        return;
    }

    if (runtime->registerModule(&kHyosModule) != he::zn::kSuccess) {
        HE_LOGW("hyos_runtime: registerModule failed");
    } else {
        HE_LOGI("hyos_runtime: registered generic backend (api=%d)", runtime->api_version);
    }
}

void on_companion_loaded(void) {
    HE_LOGI("hyos_runtime: companion loaded");
}

void on_module_connected(int fd) {
    he::companion::handle_companion_client(fd);
    if (fd >= 0) {
        close(fd);
    }
}

}  // namespace

extern "C" [[gnu::visibility("default"), gnu::used]]
he::zn::ZnModule zn_module = {
    .target_api_version = he::zn::kApiVersion,
    .onModuleLoaded = on_module_loaded,
};

extern "C" [[gnu::visibility("default"), gnu::used]]
he::zn::ZnCompanionModule zn_companion_module = {
    .target_api_version = he::zn::kApiVersion,
    .onCompanionLoaded = on_companion_loaded,
    .onModuleConnected = on_module_connected,
};
