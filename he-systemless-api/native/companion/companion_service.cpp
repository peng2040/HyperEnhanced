/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
#include "companion_service.h"

#include "atomic_io.h"
#include "clock.h"
#include "companion_protocol.h"
#include "config_store.h"
#include "json_util.h"
#include "log.h"
#include "module_meta.h"

#include <cstdio>
#include <cstring>
#include <fcntl.h>
#include <mutex>
#include <sys/file.h>
#include <unistd.h>

namespace he::companion {

namespace {

struct MergedRuntimeStatus {
    uint8_t runtime_mask = 0;
    uint8_t active = 0;
    uint8_t disabled = 0;
    uint8_t ok = 1;
    char targets[core::kMaxTargetCount][core::kMaxTargetNameLen]{};
    size_t target_count = 0;
    char error[core::kMaxErrorLen]{};
};

std::mutex g_status_mutex;
MergedRuntimeStatus g_merged_status{};

void merge_target_name_locked(const char *raw_name) {
    if (!raw_name || raw_name[0] == '\0') return;
    if (!core::is_safe_identifier(raw_name, core::kMaxTargetNameLen - 1)) return;
    for (size_t i = 0; i < g_merged_status.target_count; ++i) {
        if (std::strcmp(g_merged_status.targets[i], raw_name) == 0) {
            return;
        }
    }
    if (g_merged_status.target_count < core::kMaxTargetCount) {
        std::snprintf(
            g_merged_status.targets[g_merged_status.target_count],
            core::kMaxTargetNameLen,
            "%s",
            raw_name);
        ++g_merged_status.target_count;
    }
}

void send_reply(int fd, core::CompanionStatus status, const void *payload, uint32_t payload_size) {
    const core::CompanionReplyHeader hdr{
        .magic = core::kCompanionMagic,
        .protocol_version = core::kCompanionProtocolVersion,
        .status = static_cast<uint16_t>(status),
        .payload_size = payload_size,
    };
    if (!core::write_exact(fd, &hdr, sizeof(hdr))) return;
    if (payload_size > 0 && payload) {
        core::write_exact(fd, payload, payload_size);
    }
}

void merge_existing_status_from_disk_locked() {
    char buf[2048]{};
    size_t len = 0;
    if (!core::read_bounded_file(core::kZygiskStatusPath, buf, sizeof(buf) - 1, len) || len == 0) {
        return;
    }
    buf[len] = '\0';

    if (const char *rt_key = std::strstr(buf, "\"runtimes\":[")) {
        const char *rt_end = std::strchr(rt_key, ']');
        if (rt_end) {
            const size_t span = static_cast<size_t>(rt_end - rt_key);
            char rt_slice[256]{};
            const size_t copy_len = (span < sizeof(rt_slice) - 1) ? span : (sizeof(rt_slice) - 1);
            std::memcpy(rt_slice, rt_key, copy_len);
            rt_slice[copy_len] = '\0';
            if (std::strstr(rt_slice, core::kRuntimeZygiskV4) != nullptr) {
                g_merged_status.runtime_mask |= core::kRuntimeFlagZygiskV4;
            }
            if (std::strstr(rt_slice, core::kRuntimeHyos) != nullptr) {
                g_merged_status.runtime_mask |= core::kRuntimeFlagHyos;
            }
        }
    }

    if (std::strstr(buf, "\"active\":true") != nullptr && !g_merged_status.disabled) {
        g_merged_status.active = 1u;
    }

    if (const char *tgt_key = std::strstr(buf, "\"loadedTargets\":[")) {
        const char *p = std::strchr(tgt_key, '[');
        const char *end = p ? std::strchr(p, ']') : nullptr;
        if (p && end) {
            ++p;
            while (p < end) {
                const char *q1 = std::strchr(p, '"');
                if (!q1 || q1 >= end) break;
                const char *q2 = std::strchr(q1 + 1, '"');
                if (!q2 || q2 > end) break;
                const size_t name_len = static_cast<size_t>(q2 - (q1 + 1));
                if (name_len > 0 && name_len < core::kMaxTargetNameLen) {
                    char name[core::kMaxTargetNameLen]{};
                    std::memcpy(name, q1 + 1, name_len);
                    name[name_len] = '\0';
                    merge_target_name_locked(name);
                }
                p = q2 + 1;
            }
        }
    }
}

struct FlockGuard {
    int fd = -1;
    explicit FlockGuard(const char *path) {
        fd = open(path, O_CREAT | O_RDWR | O_CLOEXEC, 0600);
        if (fd >= 0) flock(fd, LOCK_EX);
    }
    ~FlockGuard() {
        if (fd >= 0) {
            flock(fd, LOCK_UN);
            close(fd);
        }
    }
};

bool format_and_write_status(const core::WriteStatusRequest &req, int64_t ts_ms) {
    core::ensure_dir(core::kSystemConfigDir, 0755);
    FlockGuard file_lock("/data/system/hyper_enhanced/.zygisk_status.lock");

    MergedRuntimeStatus snapshot{};
    {
        std::lock_guard<std::mutex> lock(g_status_mutex);
        merge_existing_status_from_disk_locked();
        if (req.runtime_mask != 0) {
            g_merged_status.runtime_mask |= req.runtime_mask;
        }
        g_merged_status.active = (req.active || g_merged_status.active) ? 1u : 0u;
        g_merged_status.disabled = req.disabled ? 1u : 0u;
        if (req.disabled) {
            g_merged_status.active = 0u;
        }
        g_merged_status.ok = req.ok ? g_merged_status.ok : 0u;
        if (req.ok && req.error[0] == '\0' && req.active) {
            g_merged_status.ok = 1u;
            g_merged_status.error[0] = '\0';
        }
        if (req.error[0] != '\0') {
            std::snprintf(g_merged_status.error, sizeof(g_merged_status.error), "%s", req.error);
        }

        const size_t count = (req.target_count <= core::kMaxTargetCount)
                                 ? static_cast<size_t>(req.target_count)
                                 : core::kMaxTargetCount;
        for (size_t i = 0; i < count; ++i) {
            char safe_name[core::kMaxTargetNameLen]{};
            std::memcpy(safe_name, req.targets[i], sizeof(safe_name) - 1);
            safe_name[sizeof(safe_name) - 1] = '\0';
            merge_target_name_locked(safe_name);
        }
        snapshot = g_merged_status;
    }

    char json[1792]{};
    size_t pos = 0;

    const bool active = (snapshot.active != 0);
    const bool disabled = (snapshot.disabled != 0);
    const bool ok = (snapshot.ok != 0);
    const char *state = ok ? "OK" : "FAILED";

    const int header_len = std::snprintf(
        json,
        sizeof(json),
        "{\"unitId\":\"%s\",\"moduleId\":\"%s\",\"moduleVersion\":\"%s\","
        "\"versionCode\":%d,\"channel\":\"%s\",\"apiVersion\":%d,"
        "\"active\":%s,\"disabled\":%s,\"ok\":%s,\"state\":\"%s\",\"runtimes\":[",
        core::kZygiskUnitId,
        core::kModuleId,
        core::kModuleVersion,
        static_cast<int>(core::kVersionCode),
        core::kBuildChannel,
        static_cast<int>(core::kZygiskApiVersion),
        active ? "true" : "false",
        disabled ? "true" : "false",
        ok ? "true" : "false",
        state);
    if (header_len <= 0 || static_cast<size_t>(header_len) >= sizeof(json)) {
        return false;
    }
    pos = static_cast<size_t>(header_len);

    bool first_rt = true;
    if ((snapshot.runtime_mask & core::kRuntimeFlagZygiskV4) != 0) {
        if (!core::append_literal(json, sizeof(json), pos, "\"")) return false;
        core::append_json_escaped(json, sizeof(json), pos, core::kRuntimeZygiskV4);
        if (!core::append_literal(json, sizeof(json), pos, "\"")) return false;
        first_rt = false;
    }
    if ((snapshot.runtime_mask & core::kRuntimeFlagHyos) != 0) {
        if (!first_rt && !core::append_literal(json, sizeof(json), pos, ",")) return false;
        if (!core::append_literal(json, sizeof(json), pos, "\"")) return false;
        core::append_json_escaped(json, sizeof(json), pos, core::kRuntimeHyos);
        if (!core::append_literal(json, sizeof(json), pos, "\"")) return false;
    }

    if (!core::append_literal(json, sizeof(json), pos, "],\"loadedTargets\":[")) return false;

    bool first = true;
    for (size_t i = 0; i < snapshot.target_count; ++i) {
        if (!first && !core::append_literal(json, sizeof(json), pos, ",")) return false;
        if (!core::append_literal(json, sizeof(json), pos, "\"")) return false;
        core::append_json_escaped(json, sizeof(json), pos, snapshot.targets[i]);
        if (!core::append_literal(json, sizeof(json), pos, "\"")) return false;
        first = false;
    }

    char ts_buf[64]{};
    const int ts_len = std::snprintf(
        ts_buf, sizeof(ts_buf), "],\"ts\":%lld,\"error\":\"", static_cast<long long>(ts_ms));
    if (ts_len <= 0 || static_cast<size_t>(ts_len) >= sizeof(ts_buf)) return false;
    if (!core::append_literal(json, sizeof(json), pos, ts_buf)) return false;

    char redacted_error[core::kMaxErrorLen]{};
    core::redact_text(snapshot.error, redacted_error, sizeof(redacted_error));
    core::append_json_escaped(json, sizeof(json), pos, redacted_error);

    if (!core::append_literal(json, sizeof(json), pos, "\"}\n")) return false;

    return core::write_atomic_file(
        core::kSystemConfigDir,
        core::kZygiskStatusPath,
        "zygisk_status",
        json,
        pos,
        0644,
        0755);
}

void handle_ping(int client_fd) {
    core::RuntimeConfigState cfg{};
    core::read_runtime_config_from_disk(cfg);

    core::PingReply reply{};
    reply.api_version = core::kZygiskApiVersion;
    reply.version_code = core::kVersionCode;
    reply.disabled = cfg.disabled ? 1u : 0u;
    reply.global_enabled = cfg.global_enabled ? 1u : 0u;
    reply.config_present = cfg.config_present ? 1u : 0u;
    reply.ts_ms = core::realtime_ms();
    std::snprintf(reply.module_version, sizeof(reply.module_version), "%s", core::kModuleVersion);

    send_reply(client_fd, core::CompanionStatus::kOk, &reply, sizeof(reply));
}

void handle_read_config(int client_fd) {
    core::RuntimeConfigState cfg{};
    core::read_runtime_config_from_disk(cfg);

    core::ReadConfigReply reply{};
    reply.disabled = cfg.disabled ? 1u : 0u;
    reply.global_enabled = cfg.global_enabled ? 1u : 0u;
    reply.config_present = cfg.config_present ? 1u : 0u;
    reply.host_verbose_log = cfg.host_verbose_log ? 1u : 0u;
    reply.log_level = cfg.log_level;

    send_reply(client_fd, core::CompanionStatus::kOk, &reply, sizeof(reply));
}

void handle_write_status(int client_fd, uint32_t payload_size) {
    if (payload_size != sizeof(core::WriteStatusRequest)) {
        send_reply(client_fd, core::CompanionStatus::kInvalidRequest, nullptr, 0);
        return;
    }

    core::WriteStatusRequest req{};
    if (!core::read_exact(client_fd, &req, sizeof(req))) {
        return;
    }

    const int64_t now_ms = core::realtime_ms();
    if (!format_and_write_status(req, now_ms)) {
        HE_LOGE("companion: failed to atomically write zygisk_status.json");
        send_reply(client_fd, core::CompanionStatus::kIoError, nullptr, 0);
        return;
    }

    const core::WriteStatusReply reply{.written_ts_ms = now_ms};
    send_reply(client_fd, core::CompanionStatus::kOk, &reply, sizeof(reply));
}

}  // namespace

void handle_companion_client(int client_fd) {
    if (client_fd < 0) return;
    core::set_socket_timeouts(client_fd, 2000);

    core::CompanionHeader hdr{};
    if (!core::read_exact(client_fd, &hdr, sizeof(hdr))) {
        return;
    }
    if (hdr.magic != core::kCompanionMagic ||
        hdr.protocol_version != core::kCompanionProtocolVersion) {
        send_reply(client_fd, core::CompanionStatus::kInvalidRequest, nullptr, 0);
        return;
    }

    switch (static_cast<core::CompanionOpcode>(hdr.opcode)) {
        case core::CompanionOpcode::kPing:
            if (hdr.payload_size != 0) {
                send_reply(client_fd, core::CompanionStatus::kInvalidRequest, nullptr, 0);
                return;
            }
            handle_ping(client_fd);
            return;
        case core::CompanionOpcode::kReadConfig:
            if (hdr.payload_size != 0) {
                send_reply(client_fd, core::CompanionStatus::kInvalidRequest, nullptr, 0);
                return;
            }
            handle_read_config(client_fd);
            return;
        case core::CompanionOpcode::kWriteStatus:
            handle_write_status(client_fd, hdr.payload_size);
            return;
        default:
            HE_LOGW("companion: denied unknown opcode=%u", static_cast<unsigned>(hdr.opcode));
            send_reply(client_fd, core::CompanionStatus::kDenied, nullptr, 0);
            return;
    }
}

}  // namespace he::companion
