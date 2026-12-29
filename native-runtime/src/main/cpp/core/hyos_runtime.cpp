/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Generic HyperOS 4 Rust Runtime (hyos_spawner) native target dispatcher
 * for HyperEnhanced.
 */
#include "hyos_runtime.h"
#include <cstdio>
#include <cstring>
#include <mutex>
#include <unistd.h>

namespace mihelper {
    namespace {
        std::mutex registry_mutex;
        const HyosTarget *registered_targets = nullptr;
        size_t registered_count = 0;

        struct ProcessIdentityCache {
            bool is_hyos_spawner = false;
            bool has_name = false;
            char name[128]{};
        };

        const ProcessIdentityCache &cached_process_identity() {
            static const ProcessIdentityCache cache = [] {
                ProcessIdentityCache result{};
                char executable[256]{};
                const ssize_t length =
                    readlink("/proc/self/exe", executable, sizeof(executable) - 1);
                if (length > 0) {
                    executable[length] = '\0';
                    const char *slash = std::strrchr(executable, '/');
                    result.is_hyos_spawner =
                        slash && std::strcmp(slash + 1, "hyos_spawner") == 0;
                }
                if (result.is_hyos_spawner) {
                    FILE *file = std::fopen("/proc/self/cmdline", "re");
                    if (file) {
                        const size_t count =
                            std::fread(result.name, 1, sizeof(result.name) - 1, file);
                        std::fclose(file);
                        if (count > 0) {
                            result.name[count] = '\0';
                            result.has_name = result.name[0] != '\0';
                        }
                    }
                }
                return result;
            }();
            return cache;
        }

        bool match_current_target(HyosTarget &out) {
            const ProcessIdentityCache &identity = cached_process_identity();
            if (!identity.is_hyos_spawner || !identity.has_name) return false;
            std::lock_guard lock(registry_mutex);
            if (!registered_targets || registered_count == 0) return false;
            for (size_t i = 0; i < registered_count; ++i) {
                const HyosTarget &target = registered_targets[i];
                if (target.process_name && std::strcmp(identity.name, target.process_name) == 0) {
                    out = target;
                    return true;
                }
            }
            return false;
        }
    }

    void register_hyos_targets(const HyosTarget *targets, size_t count) {
        std::lock_guard lock(registry_mutex);
        if (!targets || count == 0) {
            registered_targets = nullptr;
            registered_count = 0;
            return;
        }
        registered_targets = targets;
        registered_count = count;
    }

    bool read_process_name(char *out, size_t cap) {
        if (!out || cap < 2) return false;
        out[0] = '\0';
        const ProcessIdentityCache &identity = cached_process_identity();
        if (!identity.has_name) return false;
        const size_t len = std::strlen(identity.name);
        const size_t copy_len = len < cap - 1 ? len : cap - 1;
        std::memcpy(out, identity.name, copy_len);
        out[copy_len] = '\0';
        return out[0] != '\0';
    }

    bool is_hyos_spawner_process() {
        return cached_process_identity().is_hyos_spawner;
    }

    void start_hyos_runtime(const NativeApiEntries *entries) {
        if (!entries) return;
        HyosTarget target{};
        if (match_current_target(target) && target.start) {
            target.start(entries);
        }
    }

    void notify_hyos_library_loaded(const char *name) {
        if (!name || name[0] == '\0') return;
        HyosTarget target{};
        if (match_current_target(target) && target.on_library_loaded) {
            target.on_library_loaded(name);
        }
    }
}
