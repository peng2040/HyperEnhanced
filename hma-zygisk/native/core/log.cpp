/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
#include "log.h"

#include <cctype>
#include <cstdarg>
#include <cstdio>
#include <cstring>

namespace he::core {

namespace {

bool starts_with_ci(const char *s, const char *prefix) {
    while (*prefix) {
        if (*s == '\0') return false;
        if (std::tolower(static_cast<unsigned char>(*s)) !=
            std::tolower(static_cast<unsigned char>(*prefix))) {
            return false;
        }
        ++s;
        ++prefix;
    }
    return true;
}

bool append_str(char *out, size_t cap, size_t &pos, const char *str) {
    while (*str && pos + 1 < cap) {
        out[pos++] = *str++;
    }
    return *str == '\0';
}

bool is_secret_key_boundary(const char *start, const char *pos) {
    if (pos == start) return true;
    const char prev = *(pos - 1);
    return prev == '?' || prev == '&' || prev == ';' || prev == ' ' ||
           prev == '\t' || prev == '"' || prev == '\'' || prev == '\n' ||
           prev == '(' || prev == '[' || prev == '{' || prev == ',';
}

bool match_uid_path_prefix(const char *p, const char *&matched_prefix) {
    static constexpr const char *kPrefixes[] = {
        "/data/user/",
        "/data/user_de/",
        "/storage/emulated/",
    };
    for (const char *prefix : kPrefixes) {
        const size_t len = std::strlen(prefix);
        if (std::strncmp(p, prefix, len) == 0 &&
            std::isdigit(static_cast<unsigned char>(p[len]))) {
            matched_prefix = prefix;
            return true;
        }
    }
    return false;
}

}  // namespace

size_t redact_text(const char *input, char *out_buf, size_t out_cap) {
    if (!out_buf || out_cap == 0) return 0;
    if (!input) {
        out_buf[0] = '\0';
        return 0;
    }

    static constexpr const char *kSecretKeys[] = {
        "authorization", "cookie", "set-cookie", "x-auth-token", "x-access-token",
        "access_token", "accesstoken", "refresh_token", "refreshtoken",
        "id_token", "idtoken", "access_key", "sessionid", "session_id",
        "jsessionid", "servicetoken", "passtoken", "password", "passwd",
        "secret", "api_key", "apikey", "token", "session",
    };

    size_t out_pos = 0;
    const char *p = input;
    while (*p && out_pos + 1 < out_cap) {
        // 1. Redact Android multi-user path segments (/data/user/<uid>/ etc.)
        const char *uid_prefix = nullptr;
        if (*p == '/' && match_uid_path_prefix(p, uid_prefix)) {
            const size_t plen = std::strlen(uid_prefix);
            const char *digits = p + plen;
            while (std::isdigit(static_cast<unsigned char>(*digits))) ++digits;
            if (*digits == '/') {
                append_str(out_buf, out_cap, out_pos, uid_prefix);
                append_str(out_buf, out_cap, out_pos, "<uid>/");
                p = digits + 1;
                continue;
            }
        }

        // 2. Redact Bearer / Basic authorization tokens
        if (is_secret_key_boundary(input, p) &&
            (starts_with_ci(p, "Bearer ") || starts_with_ci(p, "Basic "))) {
            const char *space = std::strchr(p, ' ');
            const size_t scheme_len = static_cast<size_t>(space - p + 1);
            for (size_t i = 0; i < scheme_len && out_pos + 1 < out_cap; ++i) {
                out_buf[out_pos++] = p[i];
            }
            p += scheme_len;
            while (*p == ' ') ++p;
            while (*p && !std::isspace(static_cast<unsigned char>(*p)) &&
                   *p != '"' && *p != '\'' && *p != ',' && *p != ';' && *p != '&') {
                ++p;
            }
            append_str(out_buf, out_cap, out_pos, "<REDACTED>");
            continue;
        }

        // 3. Redact key=value / "key":"value" / key: value secrets
        bool matched_secret = false;
        if (is_secret_key_boundary(input, p)) {
            for (const char *key : kSecretKeys) {
                const size_t klen = std::strlen(key);
                if (!starts_with_ci(p, key)) continue;
                const char *after = p + klen;
                bool json_quoted = false;
                if (*after == '"') {
                    json_quoted = true;
                    ++after;
                }
                while (*after == ' ' || *after == '\t') ++after;
                if (*after != '=' && *after != ':') continue;
                const char sep = *after++;
                while (*after == ' ' || *after == '\t') ++after;

                // Copy key + separator verbatim
                const size_t prefix_len = static_cast<size_t>(after - p);
                for (size_t i = 0; i < prefix_len && out_pos + 1 < out_cap; ++i) {
                    out_buf[out_pos++] = p[i];
                }
                if (json_quoted && *after == '"') {
                    if (out_pos + 1 < out_cap) out_buf[out_pos++] = '"';
                    ++after;
                    while (*after && *after != '"') {
                        if (*after == '\\' && *(after + 1) != '\0') {
                            after += 2;
                        } else {
                            ++after;
                        }
                    }
                    append_str(out_buf, out_cap, out_pos, "<REDACTED>");
                    if (*after == '"') {
                        if (out_pos + 1 < out_cap) out_buf[out_pos++] = '"';
                        ++after;
                    }
                } else if (sep == ':') {
                    while (*after && *after != '\r' && *after != '\n' && *after != ',' && *after != '}') {
                        ++after;
                    }
                    append_str(out_buf, out_cap, out_pos, "<REDACTED>");
                } else {
                    while (*after && !std::isspace(static_cast<unsigned char>(*after)) &&
                           *after != '&' && *after != ';' && *after != ',' &&
                           *after != '"' && *after != '\'') {
                        ++after;
                    }
                    append_str(out_buf, out_cap, out_pos, "<REDACTED>");
                }
                p = after;
                matched_secret = true;
                break;
            }
        }
        if (matched_secret) continue;

        out_buf[out_pos++] = *p++;
    }

    out_buf[out_pos] = '\0';
    return out_pos;
}

void log_redacted(int priority, const char *fmt, ...) {
    if (!fmt) return;
    char raw[768]{};
    va_list args;
    va_start(args, fmt);
    std::vsnprintf(raw, sizeof(raw), fmt, args);
    va_end(args);

    char safe[768]{};
    redact_text(raw, safe, sizeof(safe));
    __android_log_write(priority, kZygiskLogTag, safe);
}

}  // namespace he::core
