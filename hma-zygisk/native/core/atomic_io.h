/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Atomic same-directory temp + rename file writer and bounded file reader.
 */
#pragma once

#include <sys/types.h>
#include <cstddef>

namespace he::core {

bool ensure_dir(const char *dir, mode_t mode);
bool file_exists(const char *path);

bool write_atomic_file(const char *dir,
                       const char *path,
                       const char *tmp_prefix,
                       const char *data,
                       size_t len,
                       mode_t file_mode = 0644,
                       mode_t dir_mode = 0755);

bool read_bounded_file(const char *path,
                       char *out_buf,
                       size_t cap,
                       size_t &out_len);

}  // namespace he::core
