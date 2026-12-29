/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
#include "cli_exec.h"

#include <cerrno>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fcntl.h>
#include <poll.h>
#include <sys/wait.h>
#include <unistd.h>

namespace he::cli {

namespace {

void sanitize_child_environment() {
    unsetenv("LD_PRELOAD");
    unsetenv("LD_LIBRARY_PATH");
    setenv("PATH", "/system/bin:/system/xbin:/vendor/bin", 1);
}

void set_cloexec(int fd) {
    const int flags = fcntl(fd, F_GETFD);
    if (flags >= 0) {
        fcntl(fd, F_SETFD, flags | FD_CLOEXEC);
    }
}

void drain_pipes(int out_fd, int err_fd,
                 std::string &out_buf, std::string &err_buf,
                 size_t max_bytes) {
    struct pollfd fds[2]{};
    fds[0].fd = out_fd;
    fds[0].events = POLLIN;
    fds[1].fd = err_fd;
    fds[1].events = POLLIN;

    int open_count = 2;
    char chunk[4096];
    while (open_count > 0) {
        const int rc = poll(fds, 2, -1);
        if (rc < 0) {
            if (errno == EINTR) continue;
            break;
        }
        for (int i = 0; i < 2; ++i) {
            if (fds[i].fd < 0) continue;
            if (fds[i].revents & (POLLIN | POLLHUP | POLLERR)) {
                const ssize_t n = read(fds[i].fd, chunk, sizeof(chunk));
                if (n > 0) {
                    std::string &target = (i == 0) ? out_buf : err_buf;
                    if (target.size() < max_bytes) {
                        const size_t avail = max_bytes - target.size();
                        const size_t take = (static_cast<size_t>(n) < avail)
                                                ? static_cast<size_t>(n)
                                                : avail;
                        target.append(chunk, take);
                    }
                } else if (n == 0 || (n < 0 && errno != EINTR)) {
                    close(fds[i].fd);
                    fds[i].fd = -1;
                    --open_count;
                }
            }
        }
    }
    if (fds[0].fd >= 0) close(fds[0].fd);
    if (fds[1].fd >= 0) close(fds[1].fd);
}

}  // namespace

ExecResult exec_capture(const std::string &binary_path,
                        const std::vector<std::string> &args,
                        size_t max_output_bytes) {
    ExecResult res{};
    if (binary_path.empty() || binary_path[0] != '/') {
        return res;
    }

    int out_pipe[2]{-1, -1};
    int err_pipe[2]{-1, -1};
    if (pipe(out_pipe) != 0) return res;
    if (pipe(err_pipe) != 0) {
        close(out_pipe[0]);
        close(out_pipe[1]);
        return res;
    }
    set_cloexec(out_pipe[0]);
    set_cloexec(out_pipe[1]);
    set_cloexec(err_pipe[0]);
    set_cloexec(err_pipe[1]);

    const pid_t pid = fork();
    if (pid < 0) {
        close(out_pipe[0]);
        close(out_pipe[1]);
        close(err_pipe[0]);
        close(err_pipe[1]);
        return res;
    }

    if (pid == 0) {
        dup2(out_pipe[1], STDOUT_FILENO);
        dup2(err_pipe[1], STDERR_FILENO);
        close(out_pipe[0]);
        close(out_pipe[1]);
        close(err_pipe[0]);
        close(err_pipe[1]);

        sanitize_child_environment();

        std::vector<char *> argv;
        argv.reserve(args.size() + 2);
        argv.push_back(const_cast<char *>(binary_path.c_str()));
        for (const auto &a : args) {
            argv.push_back(const_cast<char *>(a.c_str()));
        }
        argv.push_back(nullptr);

        execv(binary_path.c_str(), argv.data());
        _exit(127);
    }

    res.spawned = true;
    close(out_pipe[1]);
    close(err_pipe[1]);

    drain_pipes(out_pipe[0], err_pipe[0], res.stdout_data, res.stderr_data, max_output_bytes);

    int status = 0;
    while (waitpid(pid, &status, 0) < 0) {
        if (errno != EINTR) break;
    }
    if (WIFEXITED(status)) {
        res.exit_code = WEXITSTATUS(status);
    } else if (WIFSIGNALED(status)) {
        res.exit_code = 128 + WTERMSIG(status);
    } else {
        res.exit_code = 1;
    }
    return res;
}

int exec_stream_lines(const std::string &binary_path,
                      const std::vector<std::string> &args,
                      LineCallback on_line,
                      void *user_data) {
    if (binary_path.empty() || binary_path[0] != '/') return 1;

    int out_pipe[2]{-1, -1};
    if (pipe(out_pipe) != 0) return 1;
    set_cloexec(out_pipe[0]);
    set_cloexec(out_pipe[1]);

    const pid_t pid = fork();
    if (pid < 0) {
        close(out_pipe[0]);
        close(out_pipe[1]);
        return 1;
    }

    if (pid == 0) {
        dup2(out_pipe[1], STDOUT_FILENO);
        close(out_pipe[0]);
        close(out_pipe[1]);

        sanitize_child_environment();

        std::vector<char *> argv;
        argv.reserve(args.size() + 2);
        argv.push_back(const_cast<char *>(binary_path.c_str()));
        for (const auto &a : args) {
            argv.push_back(const_cast<char *>(a.c_str()));
        }
        argv.push_back(nullptr);

        execv(binary_path.c_str(), argv.data());
        _exit(127);
    }

    close(out_pipe[1]);

    std::string pending;
    char buf[4096];
    for (;;) {
        const ssize_t n = read(out_pipe[0], buf, sizeof(buf));
        if (n < 0) {
            if (errno == EINTR) continue;
            break;
        }
        if (n == 0) break;

        pending.append(buf, static_cast<size_t>(n));
        size_t nl = std::string::npos;
        while ((nl = pending.find('\n')) != std::string::npos) {
            std::string line = pending.substr(0, nl);
            if (!line.empty() && line.back() == '\r') line.pop_back();
            pending.erase(0, nl + 1);
            if (on_line) on_line(line, user_data);
        }
    }
    if (!pending.empty() && on_line) {
        if (pending.back() == '\r') pending.pop_back();
        on_line(pending, user_data);
    }
    close(out_pipe[0]);

    int status = 0;
    while (waitpid(pid, &status, 0) < 0) {
        if (errno != EINTR) break;
    }
    if (WIFEXITED(status)) return WEXITSTATUS(status);
    if (WIFSIGNALED(status)) return 0;  // Graceful Ctrl+C termination during --follow.
    return 1;
}

}  // namespace he::cli
