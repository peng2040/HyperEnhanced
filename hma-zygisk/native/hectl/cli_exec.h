/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Safe fork()+execv() runner for Android system binaries.
 * Never invokes a shell (/system/bin/sh, system(), popen()).
 */
#pragma once

#include <string>
#include <vector>

namespace he::cli {

struct ExecResult {
    bool spawned = false;
    int exit_code = -1;
    std::string stdout_data;
    std::string stderr_data;
};

// Executes an absolute binary path directly via execv(), clearing Termux LD_* env vars
// in the child so /system/bin/* tools run reliably from Termux, Root Shell, or adb shell.
ExecResult exec_capture(const std::string &binary_path,
                        const std::vector<std::string> &args,
                        size_t max_output_bytes = 256 * 1024);

// Streams stdout line-by-line through a redacting callback (used for `logcat --follow`).
using LineCallback = void (*)(const std::string &line, void *user_data);
int exec_stream_lines(const std::string &binary_path,
                      const std::vector<std::string> &args,
                      LineCallback on_line,
                      void *user_data);

}  // namespace he::cli
