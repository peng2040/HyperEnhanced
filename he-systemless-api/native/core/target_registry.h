/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Explicit pluggable target descriptors and unidirectional registries for both:
 * - Standard ART/Zygote runtime (Zygisk API v4)
 * - HyperOS 4 Rust Runtime (Zygisk Next hyos_runtime API v1)
 */
#pragma once

#include "companion_protocol.h"
#include "zygisk_api.h"
#include "zygisk_next_abi.h"

#include <cstddef>

namespace he::core {

struct TargetContext {
    zygisk::Api *api = nullptr;
    JNIEnv *env = nullptr;
    const char *process_name = nullptr;
    bool is_system_server = false;
    ReadConfigReply config{};
};

struct ZygiskTarget {
    const char *name = nullptr;
    bool matches_server = false;
    bool needs_post_specialize = false;
    bool (*matches_app)(const char *process_name) = nullptr;
    bool (*on_pre_server)(const TargetContext &ctx) = nullptr;
    void (*on_post_server)(const TargetContext &ctx) = nullptr;
    bool (*on_pre_app)(const TargetContext &ctx) = nullptr;
    void (*on_post_app)(const TargetContext &ctx) = nullptr;
};

struct HyosTargetContext {
    const zn::ZnApi *api = nullptr;
    void *self_handle = nullptr;
    const char *process_name = nullptr;
    const char *package_name = nullptr;
    const char *se_info = nullptr;
    ReadConfigReply config{};
};

struct HyosTarget {
    const char *name = nullptr;
    bool (*matches_app)(const char *process_name, const char *package_name) = nullptr;
    bool (*on_app_specialized)(const HyosTargetContext &ctx) = nullptr;
};

void register_targets(const ZygiskTarget *targets, size_t count);
const ZygiskTarget *registered_targets(size_t &out_count);

bool any_target_matches_app(const char *process_name);
bool any_target_matches_server();

void register_hyos_targets(const HyosTarget *targets, size_t count);
const HyosTarget *registered_hyos_targets(size_t &out_count);

bool any_hyos_target_matches(const char *process_name, const char *package_name);

}  // namespace he::core
