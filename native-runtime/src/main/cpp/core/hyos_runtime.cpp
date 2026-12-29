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

        bool match_current_target(HyosTarget &out) {
            if (!is_hyos_spawner_process()) return false;
            char proc_name[128]{};
            if (!read_process_name(proc_name, sizeof(proc_name))) return false;
            std::lock_guard lock(registry_mutex);
            if (!registered_targets || registered_count == 0) return false;
            for (size_t i = 0; i < registered_count; ++i) {
                const HyosTarget &target = registered_targets[i];
                if (target.process_name && std::strcmp(proc_name, target.process_name) == 0) {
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
        FILE *file = std::fopen("/proc/self/cmdline", "re");
        if (!file) return false;
        const size_t count = std::fread(out, 1, cap - 1, file);
        std::fclose(file);
        if (count == 0) return false;
        out[count] = '\0';
        return out[0] != '\0';
    }

    bool is_hyos_spawner_process() {
        char executable[256]{};
        const ssize_t length = readlink("/proc/self/exe", executable, sizeof(executable) - 1);
        if (length <= 0) return false;
        executable[length] = '\0';
        const char *slash = std::strrchr(executable, '/');
        return slash && std::strcmp(slash + 1, "hyos_spawner") == 0;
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
