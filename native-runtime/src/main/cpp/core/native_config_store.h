/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Generic CE/DE JSON configuration file polling cache and bounded JSON field
 * parsers for HyperEnhanced native runtime targets (-fno-exceptions -fno-rtti).
 */
#pragma once

#include <cstddef>
#include <cstdint>

namespace mihelper {
    bool parse_json_bool(const char *json, size_t len, const char *key, bool fallback);
    int parse_json_int(const char *json, size_t len, const char *key, int fallback);

    enum class ConfigRefreshResult {
        kMissing,
        kUnchanged,
        kUpdated,
    };

    class NativeConfigStore {
    public:
        static constexpr size_t kMaxConfigBytes = 65536;

        // Called whenever the active candidate file changes or is first read.
        // len == 0 indicates the matched file is empty or exceeds kMaxConfigBytes.
        using ParseCallback = void (*)(const char *json, size_t len, void *context);

        NativeConfigStore(const char *const *paths, size_t path_count);
        ~NativeConfigStore();

        NativeConfigStore(const NativeConfigStore &) = delete;
        NativeConfigStore &operator=(const NativeConfigStore &) = delete;

        // Called from the background control worker only; never from hook hot paths.
        ConfigRefreshResult refresh(ParseCallback on_change, void *context);

        void reset();

    private:
        const char *const *paths_ = nullptr;
        size_t path_count_ = 0;
        const char *cached_path_ = nullptr;
        int64_t mtime_sec_ = -1;
        int64_t mtime_nsec_ = -1;
        int64_t size_ = -1;
        char *buffer_ = nullptr;
        size_t buffer_cap_ = 0;
    };
}
