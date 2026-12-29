/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Generic atomic JSON status writer using same-directory temp file + rename
 * for HyperEnhanced native runtime targets (-fno-exceptions -fno-rtti).
 */
#include "native_status_writer.h"
#include <cerrno>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <ctime>
#include <fcntl.h>
#include <sys/stat.h>
#include <unistd.h>

namespace mihelper {
    namespace {
        int64_t realtime_ms() {
            struct timespec ts{};
            if (clock_gettime(CLOCK_REALTIME, &ts) != 0) return 0;
            return static_cast<int64_t>(ts.tv_sec) * 1000LL +
                   static_cast<int64_t>(ts.tv_nsec) / 1000000LL;
        }

        void append_json_escaped(char *out, size_t cap, size_t &pos, const char *src) {
            if (!src) return;
            for (const char *p = src; *p && pos + 2 < cap; ++p) {
                const unsigned char ch = static_cast<unsigned char>(*p);
                if (ch == '"' || ch == '\\') {
                    if (pos + 3 >= cap) break;
                    out[pos++] = '\\';
                    out[pos++] = static_cast<char>(ch);
                } else if (ch < 0x20) {
                    out[pos++] = ' ';
                } else {
                    out[pos++] = static_cast<char>(ch);
                }
            }
        }
    }

    bool write_atomic_status_file(const char *dir, const char *path,
                                  const char *tmp_prefix,
                                  const char *json, size_t len) {
        if (!dir || !path || !json || dir[0] == '\0' || path[0] == '\0') {
            return false;
        }
        if (mkdir(dir, 0700) != 0 && errno != EEXIST) {
            return false;
        }
        const char *prefix = (tmp_prefix && tmp_prefix[0] != '\0') ? tmp_prefix : "status";
        char tmp_path[256]{};
        const int tmp_len = std::snprintf(
            tmp_path,
            sizeof(tmp_path),
            "%s/%s.%d.tmp",
            dir,
            prefix,
            static_cast<int>(getpid()));
        if (tmp_len <= 0 || static_cast<size_t>(tmp_len) >= sizeof(tmp_path)) {
            return false;
        }
        const int fd = open(tmp_path, O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC, 0600);
        if (fd < 0) return false;
        size_t written = 0;
        while (written < len) {
            const ssize_t n = write(fd, json + written, len - written);
            if (n < 0) {
                if (errno == EINTR) continue;
                break;
            }
            written += static_cast<size_t>(n);
        }
        const bool closed = close(fd) == 0;
        if (written == len && closed && rename(tmp_path, path) == 0) {
            return true;
        }
        unlink(tmp_path);
        return false;
    }

    NativeStatusWriter::NativeStatusWriter(const StatusTarget *targets, size_t target_count,
                                           const char *tmp_filename_prefix)
        : targets_(targets),
          target_count_(target_count),
          tmp_prefix_((tmp_filename_prefix && tmp_filename_prefix[0] != '\0')
                          ? tmp_filename_prefix
                          : "status") {}

    void NativeStatusWriter::reset() {
        valid_ = false;
        last_ok_ = true;
        last_error_[0] = '\0';
    }

    bool NativeStatusWriter::write_if_changed(bool ok, const char *error) {
        if (!targets_ || target_count_ == 0) return false;
        const char *err_str = error ? error : "";
        if (valid_ && last_ok_ == ok &&
            std::strncmp(last_error_, err_str, sizeof(last_error_) - 1) == 0) {
            return true;
        }
        char json[512]{};
        const int header = std::snprintf(
            json,
            sizeof(json),
            "{\"ok\":%s,\"partial\":false,\"state\":\"%s\",\"ts\":%lld",
            ok ? "true" : "false",
            ok ? "OK" : "FAILED",
            static_cast<long long>(realtime_ms()));
        if (header <= 0 || static_cast<size_t>(header) >= sizeof(json)) return false;
        size_t pos = static_cast<size_t>(header);
        if (!ok && err_str[0] != '\0' && pos + 16 < sizeof(json)) {
            static constexpr const char kErrPrefix[] = ",\"error\":\"";
            std::memcpy(json + pos, kErrPrefix, sizeof(kErrPrefix) - 1);
            pos += sizeof(kErrPrefix) - 1;
            append_json_escaped(json, sizeof(json), pos, err_str);
            if (pos + 2 < sizeof(json)) json[pos++] = '"';
        }
        if (pos + 2 >= sizeof(json)) return false;
        json[pos++] = '}';
        json[pos] = '\0';

        for (size_t i = 0; i < target_count_; ++i) {
            if (write_atomic_status_file(targets_[i].dir, targets_[i].path,
                                         tmp_prefix_, json, pos)) {
                valid_ = true;
                last_ok_ = ok;
                std::strncpy(last_error_, err_str, sizeof(last_error_) - 1);
                last_error_[sizeof(last_error_) - 1] = '\0';
                return true;
            }
        }
        return false;
    }
}
