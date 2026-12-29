/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Generic CE/DE JSON configuration file polling cache and bounded JSON field
 * parsers for HyperEnhanced native runtime targets (-fno-exceptions -fno-rtti).
 */
#include "native_config_store.h"
#include <cctype>
#include <climits>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <sys/stat.h>

namespace mihelper {
    bool parse_json_bool(const char *json, size_t len, const char *key, bool fallback) {
        if (!json || !key) return fallback;
        const size_t key_len = std::strlen(key);
        if (len < key_len + 4) return fallback;
        for (size_t i = 0; i + key_len + 2 <= len; ++i) {
            if (json[i] != '"') continue;
            if (i + 1 + key_len + 1 > len) break;
            if (std::memcmp(json + i + 1, key, key_len) != 0) continue;
            if (json[i + 1 + key_len] != '"') continue;
            size_t pos = i + 1 + key_len + 1;
            while (pos < len && std::isspace(static_cast<unsigned char>(json[pos]))) ++pos;
            if (pos >= len || json[pos] != ':') continue;
            ++pos;
            while (pos < len && std::isspace(static_cast<unsigned char>(json[pos]))) ++pos;
            if (pos + 4 <= len && std::memcmp(json + pos, "true", 4) == 0) {
                const char after = pos + 4 < len ? json[pos + 4] : '\0';
                if (after == '\0' || after == ',' || after == '}' ||
                    std::isspace(static_cast<unsigned char>(after))) {
                    return true;
                }
            }
            if (pos + 5 <= len && std::memcmp(json + pos, "false", 5) == 0) {
                const char after = pos + 5 < len ? json[pos + 5] : '\0';
                if (after == '\0' || after == ',' || after == '}' ||
                    std::isspace(static_cast<unsigned char>(after))) {
                    return false;
                }
            }
        }
        return fallback;
    }

    int parse_json_int(const char *json, size_t len, const char *key, int fallback) {
        if (!json || !key) return fallback;
        const size_t key_len = std::strlen(key);
        if (len < key_len + 3) return fallback;
        for (size_t i = 0; i + key_len + 2 <= len; ++i) {
            if (json[i] != '"') continue;
            if (i + 1 + key_len + 1 > len) break;
            if (std::memcmp(json + i + 1, key, key_len) != 0) continue;
            if (json[i + 1 + key_len] != '"') continue;
            size_t pos = i + 1 + key_len + 1;
            while (pos < len && std::isspace(static_cast<unsigned char>(json[pos]))) ++pos;
            if (pos >= len || json[pos] != ':') continue;
            ++pos;
            while (pos < len && std::isspace(static_cast<unsigned char>(json[pos]))) ++pos;
            if (pos >= len) continue;
            bool negative = false;
            if (json[pos] == '-') {
                negative = true;
                ++pos;
            }
            if (pos >= len || !std::isdigit(static_cast<unsigned char>(json[pos]))) continue;
            int64_t value = 0;
            bool overflow = false;
            while (pos < len && std::isdigit(static_cast<unsigned char>(json[pos]))) {
                const int digit = json[pos] - '0';
                if (value > (static_cast<int64_t>(INT_MAX) - digit) / 10) {
                    overflow = true;
                } else {
                    value = value * 10 + digit;
                }
                ++pos;
            }
            const char after = pos < len ? json[pos] : '\0';
            if (!overflow &&
                (after == '\0' || after == ',' || after == '}' ||
                 std::isspace(static_cast<unsigned char>(after)))) {
                return static_cast<int>(negative ? -value : value);
            }
        }
        return fallback;
    }

    NativeConfigStore::NativeConfigStore(const char *const *paths, size_t path_count)
        : paths_(paths), path_count_(path_count) {}

    NativeConfigStore::~NativeConfigStore() {
        std::free(buffer_);
        buffer_ = nullptr;
        buffer_cap_ = 0;
    }

    void NativeConfigStore::reset() {
        cached_path_ = nullptr;
        mtime_sec_ = -1;
        mtime_nsec_ = -1;
        size_ = -1;
    }

    ConfigRefreshResult NativeConfigStore::refresh(ParseCallback on_change, void *context) {
        if (!paths_ || path_count_ == 0) {
            reset();
            return ConfigRefreshResult::kMissing;
        }
        for (size_t i = 0; i < path_count_; ++i) {
            const char *path = paths_[i];
            if (!path || path[0] == '\0') continue;
            struct stat st{};
            if (stat(path, &st) != 0) continue;
            const int64_t sec = static_cast<int64_t>(st.st_mtim.tv_sec);
            const int64_t nsec = static_cast<int64_t>(st.st_mtim.tv_nsec);
            const int64_t size = static_cast<int64_t>(st.st_size);
            if (cached_path_ && std::strcmp(cached_path_, path) == 0 &&
                mtime_sec_ == sec && mtime_nsec_ == nsec && size_ == size) {
                return ConfigRefreshResult::kUnchanged;
            }
            if (size <= 0 || static_cast<uint64_t>(size) > kMaxConfigBytes) {
                cached_path_ = path;
                mtime_sec_ = sec;
                mtime_nsec_ = nsec;
                size_ = size;
                if (on_change) {
                    on_change("", 0, context);
                }
                return ConfigRefreshResult::kUpdated;
            }
            FILE *f = std::fopen(path, "re");
            if (!f) continue;
            const size_t required_cap = static_cast<size_t>(size) + 1;
            if (buffer_cap_ < required_cap) {
                char *resized = static_cast<char *>(std::realloc(buffer_, required_cap));
                if (!resized) {
                    std::fclose(f);
                    return ConfigRefreshResult::kUnchanged;
                }
                buffer_ = resized;
                buffer_cap_ = required_cap;
            }
            const size_t n = std::fread(buffer_, 1, static_cast<size_t>(size), f);
            const bool read_error = std::ferror(f) != 0;
            std::fclose(f);
            if (read_error) {
                return ConfigRefreshResult::kUnchanged;
            }
            buffer_[n] = '\0';
            if (on_change) {
                on_change(buffer_, n, context);
            }
            cached_path_ = path;
            mtime_sec_ = sec;
            mtime_nsec_ = nsec;
            size_ = size;
            return ConfigRefreshResult::kUpdated;
        }
        reset();
        return ConfigRefreshResult::kMissing;
    }
}
