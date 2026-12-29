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
    return std::strcmp(process_name, core::kMainAppPackage) == 0;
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

}  // namespace he::targets
