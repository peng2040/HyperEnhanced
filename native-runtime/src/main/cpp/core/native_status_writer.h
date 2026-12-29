/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Generic atomic JSON status writer using same-directory temp file + rename
 * for HyperEnhanced native runtime targets (-fno-exceptions -fno-rtti).
 */
#pragma once

#include <cstddef>

namespace mihelper {
    struct StatusTarget {
        const char *dir;
        const char *path;
    };

    bool write_atomic_status_file(const char *dir, const char *path,
                                  const char *tmp_prefix,
                                  const char *json, size_t len);

    class NativeStatusWriter {
    public:
        NativeStatusWriter(const StatusTarget *targets, size_t target_count,
                           const char *tmp_filename_prefix);

        bool write_if_changed(bool ok, const char *error = nullptr);

        void reset();

    private:
        const StatusTarget *targets_ = nullptr;
        size_t target_count_ = 0;
        const char *tmp_prefix_ = "status";
        bool valid_ = false;
        bool last_ok_ = true;
        char last_error_[192]{};
    };
}
