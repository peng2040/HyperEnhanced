/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Bounded JSON parsing and escaping utilities (-fno-exceptions -fno-rtti).
 */
#pragma once

#include <cstddef>
#include <cstdint>

namespace he::core {

bool parse_json_bool(const char *json, size_t len, const char *key, bool fallback);
int parse_json_int(const char *json, size_t len, const char *key, int fallback);
int64_t parse_json_int64(const char *json, size_t len, const char *key, int64_t fallback);
bool parse_json_string(const char *json, size_t len, const char *key,
                       char *out_buf, size_t out_cap);

void append_json_escaped(char *out, size_t cap, size_t &pos, const char *src);
bool append_literal(char *out, size_t cap, size_t &pos, const char *lit);
bool is_safe_identifier(const char *s, size_t max_len);

}  // namespace he::core
