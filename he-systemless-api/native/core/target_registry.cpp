/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
#include "target_registry.h"

namespace he::core {

namespace {

const ZygiskTarget *g_targets = nullptr;
size_t g_target_count = 0;

const HyosTarget *g_hyos_targets = nullptr;
size_t g_hyos_target_count = 0;

}  // namespace

void register_targets(const ZygiskTarget *targets, size_t count) {
    g_targets = targets;
    g_target_count = count;
}

const ZygiskTarget *registered_targets(size_t &out_count) {
    out_count = g_target_count;
    return g_targets;
}

bool any_target_matches_app(const char *process_name) {
    if (!g_targets || g_target_count == 0 || !process_name || process_name[0] == '\0') {
        return false;
    }
    for (size_t i = 0; i < g_target_count; ++i) {
        if (g_targets[i].matches_app && g_targets[i].matches_app(process_name)) {
            return true;
        }
    }
    return false;
}

bool any_target_matches_server() {
    if (!g_targets || g_target_count == 0) return false;
    for (size_t i = 0; i < g_target_count; ++i) {
        if (g_targets[i].matches_server) return true;
    }
    return false;
}

void register_hyos_targets(const HyosTarget *targets, size_t count) {
    g_hyos_targets = targets;
    g_hyos_target_count = count;
}

const HyosTarget *registered_hyos_targets(size_t &out_count) {
    out_count = g_hyos_target_count;
    return g_hyos_targets;
}

bool any_hyos_target_matches(const char *process_name, const char *package_name) {
    if (!g_hyos_targets || g_hyos_target_count == 0) return false;
    if ((!process_name || process_name[0] == '\0') && (!package_name || package_name[0] == '\0')) {
        return false;
    }
    for (size_t i = 0; i < g_hyos_target_count; ++i) {
        if (g_hyos_targets[i].matches_app &&
            g_hyos_targets[i].matches_app(process_name, package_name)) {
            return true;
        }
    }
    return false;
}

}  // namespace he::core
