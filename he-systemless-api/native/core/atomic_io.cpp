/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
#include "atomic_io.h"

#include <atomic>
#include <cerrno>
#include <cstdio>
#include <cstring>
#include <fcntl.h>
#include <sys/stat.h>
#include <unistd.h>

namespace he::core {

bool ensure_dir(const char *dir, mode_t mode) {
    if (!dir || dir[0] == '\0') return false;
    struct stat st {};
    if (stat(dir, &st) == 0) {
        return S_ISDIR(st.st_mode);
    }
    if (mkdir(dir, mode) == 0) {
        chmod(dir, mode);
        return true;
    }
    return errno == EEXIST;
}

bool file_exists(const char *path) {
    if (!path || path[0] == '\0') return false;
    struct stat st {};
    return stat(path, &st) == 0;
}

bool write_atomic_file(const char *dir,
                       const char *path,
                       const char *tmp_prefix,
                       const char *data,
                       size_t len,
                       mode_t file_mode,
                       mode_t dir_mode) {
    if (!dir || !path || !data || dir[0] == '\0' || path[0] == '\0') {
        return false;
    }
    if (!ensure_dir(dir, dir_mode)) {
        return false;
    }

    static std::atomic<uint32_t> g_tmp_seq{0};
    const uint32_t seq = g_tmp_seq.fetch_add(1u, std::memory_order_relaxed);
    const char *prefix = (tmp_prefix && tmp_prefix[0] != '\0') ? tmp_prefix : ".tmp";
    char tmp_path[320]{};
    const int n = std::snprintf(
        tmp_path,
        sizeof(tmp_path),
        "%s/.%s.%d.%u.tmp",
        dir,
        prefix,
        static_cast<int>(getpid()),
        seq);
    if (n <= 0 || static_cast<size_t>(n) >= sizeof(tmp_path)) {
        return false;
    }

    const int fd = open(tmp_path, O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC, file_mode);
    if (fd < 0) {
        return false;
    }

    size_t written = 0;
    while (written < len) {
        const ssize_t w = write(fd, data + written, len - written);
        if (w < 0) {
            if (errno == EINTR) continue;
            break;
        }
        written += static_cast<size_t>(w);
    }

    const bool mode_ok = (fchmod(fd, file_mode) == 0);
    const bool closed = (close(fd) == 0);
    if (written == len && mode_ok && closed && rename(tmp_path, path) == 0) {
        return true;
    }

    unlink(tmp_path);
    return false;
}

bool read_bounded_file(const char *path,
                       char *out_buf,
                       size_t cap,
                       size_t &out_len) {
    out_len = 0;
    if (!path || !out_buf || cap < 2) return false;
    out_buf[0] = '\0';

    const int fd = open(path, O_RDONLY | O_CLOEXEC);
    if (fd < 0) return false;

    size_t total = 0;
    while (total + 1 < cap) {
        const ssize_t r = read(fd, out_buf + total, cap - 1 - total);
        if (r < 0) {
            if (errno == EINTR) continue;
            close(fd);
            out_buf[0] = '\0';
            out_len = 0;
            return false;
        }
        if (r == 0) break;
        total += static_cast<size_t>(r);
    }
    close(fd);
    out_buf[total] = '\0';
    out_len = total;
    return true;
}

}  // namespace he::core
