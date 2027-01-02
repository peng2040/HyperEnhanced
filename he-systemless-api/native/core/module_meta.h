/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Canonical metadata and filesystem path constants for HE-systemless-API
 * (Systemless overlay/bind mount API + dual-runtime Zygisk v4 / hyos_runtime).
 */
#pragma once

#include <cstdint>

#ifndef HE_MODULE_VERSION
#define HE_MODULE_VERSION "1.2.0-RC1"
#endif

#ifndef HE_VERSION_CODE
#define HE_VERSION_CODE 6
#endif

#ifndef HE_BUILD_CHANNEL
#define HE_BUILD_CHANNEL "debug"
#endif

namespace he::core {

inline constexpr const char *kModuleId = "he_systemless_api";
inline constexpr const char *kModuleVersion = HE_MODULE_VERSION;
inline constexpr int32_t kVersionCode = HE_VERSION_CODE;
inline constexpr const char *kBuildChannel = HE_BUILD_CHANNEL;
inline constexpr int32_t kZygiskApiVersion = 4;
inline constexpr int32_t kZnApiVersion = 4;
inline constexpr int32_t kZnHyosApiVersion = 1;
inline constexpr const char *kZygiskUnitId = "zygisk_backend";

inline constexpr const char *kRuntimeZygiskV4 = "zygisk_v4";
inline constexpr const char *kRuntimeHyos = "hyos_runtime";

inline constexpr const char *kMainAppPackage = "com.hyper.enhanced";
inline constexpr const char *kPublicMainAppPackage = "io.github.peng2040.hyperenhanced";
inline constexpr const char *kUiPreviewPackage = "com.hyper.enhanced.ui";
inline constexpr const char *kHyosBeaconPackage = "com.miui.home";
inline constexpr const char *kSystemConfigDir = "/data/system/hyper_enhanced";
inline constexpr const char *kSystemHookConfigPath = "/data/system/hyper_enhanced/hook_config.json";
inline constexpr const char *kZygiskDisablePath = "/data/system/hyper_enhanced/zygisk_disable";
inline constexpr const char *kSystemlessApiDir = "/data/system/hyper_enhanced/systemless_api";
inline constexpr const char *kSystemlessMountsDir = "/data/system/hyper_enhanced/systemless_api/mounts.d";
inline constexpr const char *kSystemlessMountStatusPath = "/data/system/hyper_enhanced/systemless_api/mount_status.json";
inline constexpr const char *kZygiskStatusPath = "/data/system/hyper_enhanced/zygisk_status.json";
inline constexpr const char *kModulePropPath = "/data/adb/modules/he_systemless_api/module.prop";

}  // namespace he::core
