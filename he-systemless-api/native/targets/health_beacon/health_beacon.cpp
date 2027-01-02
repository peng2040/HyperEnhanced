/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
#include "health_beacon.h"

#include "companion_protocol.h"
#include "log.h"
#include "module_meta.h"

#include <cstring>
#include <unistd.h>

namespace he::targets {

namespace {

bool matches_beacon_app(const char *process_name) {
    if (!process_name) return false;
    return std::strcmp(process_name, core::kMainAppPackage) == 0 ||
           std::strcmp(process_name, core::kPublicMainAppPackage) == 0;
}

bool run_beacon_probe(const core::TargetContext &ctx) {
    if (!ctx.api) return false;

    const int fd = ctx.api->connectCompanion();
    if (fd < 0) {
        HE_LOGW("health_beacon: connectCompanion failed in %s",
                ctx.process_name ? ctx.process_name : "unknown");
        return false;
    }

    core::PingReply reply{};
    const bool ok = core::companion_ping(fd, reply);
    close(fd);

    if (!ok) {
        HE_LOGW("health_beacon: companion ping failed in %s",
                ctx.process_name ? ctx.process_name : "unknown");
        return false;
    }

    HE_LOGI("health_beacon: ok proc=%s ver=%s api=%d disabled=%u global=%u",
            ctx.process_name ? ctx.process_name : "unknown",
            reply.module_version,
            reply.api_version,
            static_cast<unsigned>(reply.disabled),
            static_cast<unsigned>(reply.global_enabled));
    return true;
}

bool matches_hyos_beacon_app(const char *process_name, const char *package_name) {
    const char *candidate_pkg = package_name ? package_name : "";
    const char *candidate_proc = process_name ? process_name : "";
    return std::strcmp(candidate_pkg, core::kHyosBeaconPackage) == 0 ||
           std::strcmp(candidate_proc, core::kHyosBeaconPackage) == 0 ||
           std::strcmp(candidate_pkg, core::kMainAppPackage) == 0 ||
           std::strcmp(candidate_pkg, core::kPublicMainAppPackage) == 0;
}

// Post-fork safe: no threads, no heavy heap allocations, single short companion ping.
bool run_hyos_beacon_probe(const core::HyosTargetContext &ctx) {
    if (!ctx.api || !ctx.api->connectCompanion) return false;

    const int fd = ctx.api->connectCompanion(ctx.self_handle);
    if (fd < 0) {
        HE_LOGW("hyos_health_beacon: connectCompanion failed in %s",
                ctx.process_name ? ctx.process_name : "unknown");
        return false;
    }

    core::PingReply reply{};
    const bool ok = core::companion_ping(fd, reply);
    close(fd);

    if (!ok) {
        HE_LOGW("hyos_health_beacon: companion ping failed in %s",
                ctx.process_name ? ctx.process_name : "unknown");
        return false;
    }

    HE_LOGI("hyos_health_beacon: ok pkg=%s ver=%s api=%d disabled=%u global=%u",
            ctx.package_name ? ctx.package_name : "unknown",
            reply.module_version,
            reply.api_version,
            static_cast<unsigned>(reply.disabled),
            static_cast<unsigned>(reply.global_enabled));
    return true;
}

}  // namespace

core::ZygiskTarget health_beacon_target() {
    return core::ZygiskTarget{
        .name = "health_beacon",
        .matches_server = true,
        .needs_post_specialize = false,
        .matches_app = matches_beacon_app,
        .on_pre_server = run_beacon_probe,
        .on_post_server = nullptr,
        .on_pre_app = run_beacon_probe,
        .on_post_app = nullptr,
    };
}

core::HyosTarget hyos_health_beacon_target() {
    return core::HyosTarget{
        .name = "hyos_health_beacon",
        .matches_app = matches_hyos_beacon_app,
        .on_app_specialized = run_hyos_beacon_probe,
    };
}

}  // namespace he::targets
