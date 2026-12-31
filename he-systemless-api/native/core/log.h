/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Redacting logger for HyperEnhanced Zygisk backend (-fno-exceptions -fno-rtti).
 */
#pragma once

#include <android/log.h>
#include <cstddef>

namespace he::core {

inline constexpr const char *kZygiskLogTag = "Zygisk";

// Redacts tokens, credentials, and Android user-id path segments into out_buf.
size_t redact_text(const char *input, char *out_buf, size_t out_cap);

void log_redacted(int priority, const char *fmt, ...) __attribute__((format(printf, 2, 3)));

}  // namespace he::core

#define HE_LOGD(...) ::he::core::log_redacted(ANDROID_LOG_DEBUG, __VA_ARGS__)
#define HE_LOGI(...) ::he::core::log_redacted(ANDROID_LOG_INFO, __VA_ARGS__)
#define HE_LOGW(...) ::he::core::log_redacted(ANDROID_LOG_WARN, __VA_ARGS__)
#define HE_LOGE(...) ::he::core::log_redacted(ANDROID_LOG_ERROR, __VA_ARGS__)
