/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Explicit pluggable Zygisk target descriptor and unidirectional registry.
 * Mirrors :native-runtime's HyosTarget registration pattern.
 */
#pragma once

#include "companion_protocol.h"
#include "zygisk_api.h"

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

void register_targets(const ZygiskTarget *targets, size_t count);
const ZygiskTarget *registered_targets(size_t &out_count);

bool any_target_matches_app(const char *process_name);
bool any_target_matches_server();

}  // namespace he::core
