/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Strict whitelist binary IPC protocol between Zygisk module processes and
 * the root Companion handler. Arbitrary command execution is structurally impossible.
 */
#pragma once

#include <cstddef>
#include <cstdint>

namespace he::core {

inline constexpr uint32_t kCompanionMagic = 0x48455A31u;  // "HEZ1"
inline constexpr uint16_t kCompanionProtocolVersion = 2u;

inline constexpr size_t kMaxTargetCount = 8;
inline constexpr size_t kMaxTargetNameLen = 40;
inline constexpr size_t kMaxErrorLen = 192;
inline constexpr size_t kMaxProcessNameLen = 64;
inline constexpr size_t kMaxVersionLen = 32;

inline constexpr uint8_t kRuntimeFlagZygiskV4 = (1u << 0);
inline constexpr uint8_t kRuntimeFlagHyos = (1u << 1);

// Explicit whitelist opcodes ONLY. Any other opcode is denied immediately.
enum class CompanionOpcode : uint16_t {
    kPing = 1,
    kReadConfig = 2,
    kWriteStatus = 3,
};

enum class CompanionStatus : uint16_t {
    kOk = 0,
    kInvalidRequest = 1,
    kDenied = 2,
    kIoError = 3,
};

struct CompanionHeader {
    uint32_t magic;
    uint16_t protocol_version;
    uint16_t opcode;
    uint32_t payload_size;
};

struct CompanionReplyHeader {
    uint32_t magic;
    uint16_t protocol_version;
    uint16_t status;
    uint32_t payload_size;
};

struct PingReply {
    int32_t api_version;
    int32_t version_code;
    uint8_t disabled;
    uint8_t global_enabled;
    uint8_t config_present;
    uint8_t reserved;
    int64_t ts_ms;
    char module_version[kMaxVersionLen];
};

struct ReadConfigReply {
    uint8_t disabled;
    uint8_t global_enabled;
    uint8_t config_present;
    uint8_t host_verbose_log;
    int32_t log_level;
};

struct WriteStatusRequest {
    uint8_t active;
    uint8_t disabled;
    uint8_t ok;
    uint8_t target_count;
    uint8_t runtime_mask;
    uint8_t reserved[3];
    char source_process[kMaxProcessNameLen];
    char targets[kMaxTargetCount][kMaxTargetNameLen];
    char error[kMaxErrorLen];
};

struct WriteStatusReply {
    int64_t written_ts_ms;
};

bool set_socket_timeouts(int fd, int timeout_ms);
bool read_exact(int fd, void *buf, size_t len);
bool write_exact(int fd, const void *buf, size_t len);

// Client helpers (fd is obtained from Api::connectCompanion(); caller still closes fd).
bool companion_ping(int fd, PingReply &out_reply);
bool companion_read_config(int fd, ReadConfigReply &out_reply);
bool companion_write_status(int fd, const WriteStatusRequest &req, WriteStatusReply &out_reply);

}  // namespace he::core
