/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
#include "json_util.h"

#include <cctype>
#include <climits>
#include <cstring>

namespace he::core {

namespace {

bool find_json_value_pos(const char *json, size_t len, const char *key, size_t &out_pos) {
    if (!json || !key) return false;
    const size_t key_len = std::strlen(key);
    if (key_len == 0 || len < key_len + 3) return false;

    for (size_t i = 0; i + key_len + 2 <= len; ++i) {
        if (json[i] != '"') continue;
        if (std::memcmp(json + i + 1, key, key_len) != 0) continue;
        if (json[i + 1 + key_len] != '"') continue;

        size_t pos = i + 1 + key_len + 1;
        while (pos < len && std::isspace(static_cast<unsigned char>(json[pos]))) ++pos;
        if (pos >= len || json[pos] != ':') continue;
        ++pos;
        while (pos < len && std::isspace(static_cast<unsigned char>(json[pos]))) ++pos;
        if (pos >= len) continue;
        out_pos = pos;
        return true;
    }
    return false;
}

bool is_value_terminator(char ch) {
    return ch == '\0' || ch == ',' || ch == '}' || ch == ']' ||
           std::isspace(static_cast<unsigned char>(ch));
}

}  // namespace

bool parse_json_bool(const char *json, size_t len, const char *key, bool fallback) {
    size_t pos = 0;
    if (!find_json_value_pos(json, len, key, pos)) return fallback;

    if (pos + 4 <= len && std::memcmp(json + pos, "true", 4) == 0) {
        const char after = (pos + 4 < len) ? json[pos + 4] : '\0';
        if (is_value_terminator(after)) return true;
    }
    if (pos + 5 <= len && std::memcmp(json + pos, "false", 5) == 0) {
        const char after = (pos + 5 < len) ? json[pos + 5] : '\0';
        if (is_value_terminator(after)) return false;
    }
    return fallback;
}

int parse_json_int(const char *json, size_t len, const char *key, int fallback) {
    const int64_t val = parse_json_int64(json, len, key, static_cast<int64_t>(fallback));
    if (val < INT_MIN || val > INT_MAX) return fallback;
    return static_cast<int>(val);
}

int64_t parse_json_int64(const char *json, size_t len, const char *key, int64_t fallback) {
    size_t pos = 0;
    if (!find_json_value_pos(json, len, key, pos)) return fallback;

    bool negative = false;
    if (json[pos] == '-') {
        negative = true;
        ++pos;
    }
    if (pos >= len || !std::isdigit(static_cast<unsigned char>(json[pos]))) return fallback;

    uint64_t value = 0;
    const uint64_t limit = negative ? (static_cast<uint64_t>(INT64_MAX) + 1ULL)
                                    : static_cast<uint64_t>(INT64_MAX);
    while (pos < len && std::isdigit(static_cast<unsigned char>(json[pos]))) {
        const uint64_t digit = static_cast<uint64_t>(json[pos] - '0');
        if (value > (limit - digit) / 10ULL) return fallback;
        value = value * 10ULL + digit;
        ++pos;
    }

    const char after = (pos < len) ? json[pos] : '\0';
    if (!is_value_terminator(after)) return fallback;
    if (negative) {
        if (value == static_cast<uint64_t>(INT64_MAX) + 1ULL) return INT64_MIN;
        return -static_cast<int64_t>(value);
    }
    return static_cast<int64_t>(value);
}

bool parse_json_string(const char *json, size_t len, const char *key,
                       char *out_buf, size_t out_cap) {
    if (!out_buf || out_cap == 0) return false;
    out_buf[0] = '\0';

    size_t pos = 0;
    if (!find_json_value_pos(json, len, key, pos)) return false;
    if (json[pos] != '"') return false;
    ++pos;

    size_t out_pos = 0;
    while (pos < len && json[pos] != '"') {
        char ch = json[pos++];
        if (ch == '\\' && pos < len) {
            const char esc = json[pos++];
            switch (esc) {
                case '"': ch = '"'; break;
                case '\\': ch = '\\'; break;
                case '/': ch = '/'; break;
                case 'n': ch = '\n'; break;
                case 'r': ch = '\r'; break;
                case 't': ch = '\t'; break;
                default: ch = esc; break;
            }
        }
        if (out_pos + 1 < out_cap) {
            out_buf[out_pos++] = ch;
        }
    }
    if (pos >= len || json[pos] != '"') {
        out_buf[0] = '\0';
        return false;
    }
    out_buf[out_pos] = '\0';
    return true;
}

void append_json_escaped(char *out, size_t cap, size_t &pos, const char *src) {
    if (!out || !src || cap == 0) return;
    for (const char *p = src; *p && pos + 2 < cap; ++p) {
        const unsigned char ch = static_cast<unsigned char>(*p);
        if (ch == '"' || ch == '\\') {
            if (pos + 3 >= cap) break;
            out[pos++] = '\\';
            out[pos++] = static_cast<char>(ch);
        } else if (ch == '\n') {
            if (pos + 3 >= cap) break;
            out[pos++] = '\\';
            out[pos++] = 'n';
        } else if (ch == '\r') {
            if (pos + 3 >= cap) break;
            out[pos++] = '\\';
            out[pos++] = 'r';
        } else if (ch == '\t') {
            if (pos + 3 >= cap) break;
            out[pos++] = '\\';
            out[pos++] = 't';
        } else if (ch < 0x20) {
            out[pos++] = ' ';
        } else {
            out[pos++] = static_cast<char>(ch);
        }
    }
}

bool append_literal(char *out, size_t cap, size_t &pos, const char *lit) {
    if (!out || !lit) return false;
    const size_t len = std::strlen(lit);
    if (pos + len >= cap) return false;
    std::memcpy(out + pos, lit, len);
    pos += len;
    out[pos] = '\0';
    return true;
}

bool is_safe_identifier(const char *s, size_t max_len) {
    if (!s || s[0] == '\0') return false;
    size_t len = 0;
    for (const char *p = s; *p; ++p) {
        ++len;
        if (len > max_len) return false;
        const unsigned char ch = static_cast<unsigned char>(*p);
        const bool ok = std::isalnum(ch) || ch == '_' || ch == '-' || ch == '.' || ch == ':';
        if (!ok) return false;
        if (ch == '.' && *(p + 1) == '.') return false;
    }
    return true;
}

}  // namespace he::core
