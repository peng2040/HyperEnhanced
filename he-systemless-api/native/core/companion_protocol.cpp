/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
#include "companion_protocol.h"

#include <cerrno>
#include <cstring>
#include <sys/socket.h>
#include <sys/time.h>
#include <unistd.h>

namespace he::core {

bool set_socket_timeouts(int fd, int timeout_ms) {
    if (fd < 0 || timeout_ms <= 0) return false;
    struct timeval tv {};
    tv.tv_sec = timeout_ms / 1000;
    tv.tv_usec = (timeout_ms % 1000) * 1000;
    const bool rcv_ok = setsockopt(fd, SOL_SOCKET, SO_RCVTIMEO, &tv, sizeof(tv)) == 0;
    const bool snd_ok = setsockopt(fd, SOL_SOCKET, SO_SNDTIMEO, &tv, sizeof(tv)) == 0;
    return rcv_ok && snd_ok;
}

bool read_exact(int fd, void *buf, size_t len) {
    if (fd < 0) return false;
    if (len == 0) return true;
    auto *p = static_cast<uint8_t *>(buf);
    size_t remaining = len;
    while (remaining > 0) {
        const ssize_t n = recv(fd, p, remaining, 0);
        if (n < 0) {
            if (errno == EINTR) continue;
            return false;
        }
        if (n == 0) return false;
        p += static_cast<size_t>(n);
        remaining -= static_cast<size_t>(n);
    }
    return true;
}

bool write_exact(int fd, const void *buf, size_t len) {
    if (fd < 0) return false;
    if (len == 0) return true;
    const auto *p = static_cast<const uint8_t *>(buf);
    size_t remaining = len;
    while (remaining > 0) {
        const ssize_t n = send(fd, p, remaining, MSG_NOSIGNAL);
        if (n < 0) {
            if (errno == EINTR) continue;
            return false;
        }
        if (n == 0) return false;
        p += static_cast<size_t>(n);
        remaining -= static_cast<size_t>(n);
    }
    return true;
}

namespace {

bool send_request_and_read_reply(int fd,
                                 CompanionOpcode opcode,
                                 const void *req_payload,
                                 uint32_t req_size,
                                 void *reply_payload,
                                 uint32_t expected_reply_size) {
    if (fd < 0) return false;
    set_socket_timeouts(fd, 2000);

    const CompanionHeader hdr{
        .magic = kCompanionMagic,
        .protocol_version = kCompanionProtocolVersion,
        .opcode = static_cast<uint16_t>(opcode),
        .payload_size = req_size,
    };
    if (!write_exact(fd, &hdr, sizeof(hdr))) return false;
    if (req_size > 0 && !write_exact(fd, req_payload, req_size)) return false;

    CompanionReplyHeader reply_hdr{};
    if (!read_exact(fd, &reply_hdr, sizeof(reply_hdr))) return false;
    if (reply_hdr.magic != kCompanionMagic ||
        reply_hdr.protocol_version != kCompanionProtocolVersion ||
        reply_hdr.status != static_cast<uint16_t>(CompanionStatus::kOk) ||
        reply_hdr.payload_size != expected_reply_size) {
        return false;
    }

    if (expected_reply_size > 0) {
        if (!read_exact(fd, reply_payload, expected_reply_size)) return false;
    }
    return true;
}

}  // namespace

bool companion_ping(int fd, PingReply &out_reply) {
    std::memset(&out_reply, 0, sizeof(out_reply));
    return send_request_and_read_reply(
        fd,
        CompanionOpcode::kPing,
        nullptr,
        0,
        &out_reply,
        sizeof(out_reply));
}

bool companion_read_config(int fd, ReadConfigReply &out_reply) {
    std::memset(&out_reply, 0, sizeof(out_reply));
    return send_request_and_read_reply(
        fd,
        CompanionOpcode::kReadConfig,
        nullptr,
        0,
        &out_reply,
        sizeof(out_reply));
}

bool companion_write_status(int fd, const WriteStatusRequest &req, WriteStatusReply &out_reply) {
    std::memset(&out_reply, 0, sizeof(out_reply));
    return send_request_and_read_reply(
        fd,
        CompanionOpcode::kWriteStatus,
        &req,
        sizeof(req),
        &out_reply,
        sizeof(out_reply));
}

}  // namespace he::core
