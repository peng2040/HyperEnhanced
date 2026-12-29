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

namespace he::companion {

namespace {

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

bool format_and_write_status(const core::WriteStatusRequest &req, int64_t ts_ms) {
    char json[1536]{};
    size_t pos = 0;

    const bool active = (req.active != 0);
    const bool disabled = (req.disabled != 0);
    const bool ok = (req.ok != 0);
    const char *state = ok ? "OK" : "FAILED";

    const int header_len = std::snprintf(
        json,
        sizeof(json),
        "{\"unitId\":\"%s\",\"moduleId\":\"%s\",\"moduleVersion\":\"%s\","
        "\"versionCode\":%d,\"channel\":\"%s\",\"apiVersion\":%d,"
        "\"active\":%s,\"disabled\":%s,\"ok\":%s,\"state\":\"%s\",\"loadedTargets\":[",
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

    const size_t count = (req.target_count <= core::kMaxTargetCount)
                             ? static_cast<size_t>(req.target_count)
                             : core::kMaxTargetCount;
    bool first = true;
    for (size_t i = 0; i < count; ++i) {
        char safe_name[core::kMaxTargetNameLen]{};
        std::memcpy(safe_name, req.targets[i], sizeof(safe_name) - 1);
        safe_name[sizeof(safe_name) - 1] = '\0';
        if (!core::is_safe_identifier(safe_name, core::kMaxTargetNameLen - 1)) {
            continue;
        }
        if (!first && !core::append_literal(json, sizeof(json), pos, ",")) return false;
        if (!core::append_literal(json, sizeof(json), pos, "\"")) return false;
        core::append_json_escaped(json, sizeof(json), pos, safe_name);
        if (!core::append_literal(json, sizeof(json), pos, "\"")) return false;
        first = false;
    }

    char ts_buf[64]{};
    const int ts_len = std::snprintf(
        ts_buf, sizeof(ts_buf), "],\"ts\":%lld,\"error\":\"", static_cast<long long>(ts_ms));
    if (ts_len <= 0 || static_cast<size_t>(ts_len) >= sizeof(ts_buf)) return false;
    if (!core::append_literal(json, sizeof(json), pos, ts_buf)) return false;

    char raw_error[core::kMaxErrorLen]{};
    std::memcpy(raw_error, req.error, sizeof(raw_error) - 1);
    raw_error[sizeof(raw_error) - 1] = '\0';

    char redacted_error[core::kMaxErrorLen]{};
    core::redact_text(raw_error, redacted_error, sizeof(redacted_error));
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
