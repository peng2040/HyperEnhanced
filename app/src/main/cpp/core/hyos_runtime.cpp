/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Generic HyperOS 4 Rust Runtime (hyos_spawner) native target dispatcher
 * for HyperEnhanced.
 */
#include "core/hyos_runtime.h"
#include "targets/miuihome/home_runtime.h"
#include <cstdio>
#include <cstring>
#include <unistd.h>

namespace mihelper {
    namespace {
        struct HyosTarget {
            const char *process_name;
            void (*start)(const NativeApiEntries *);
            void (*on_library_loaded)(const char *);
        };

        constexpr HyosTarget kTargets[] = {
            {"com.miui.home", start_home_runtime, notify_home_library_loaded},
        };

        const HyosTarget *match_current_target() {
            if (!is_hyos_spawner_process()) return nullptr;
            char proc_name[128]{};
            if (!read_process_name(proc_name, sizeof(proc_name))) return nullptr;
            for (const HyosTarget &target : kTargets) {
                if (std::strcmp(proc_name, target.process_name) == 0) {
                    return &target;
                }
            }
            return nullptr;
        }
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
        const HyosTarget *target = match_current_target();
        if (target && target->start) {
            target->start(entries);
        }
    }

    void notify_hyos_library_loaded(const char *name) {
        if (!name || name[0] == '\0') return;
        const HyosTarget *target = match_current_target();
        if (target && target->on_library_loaded) {
            target->on_library_loaded(name);
        }
    }
}
