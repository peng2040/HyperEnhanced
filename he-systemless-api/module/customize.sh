#!/system/bin/sh
# SPDX-License-Identifier: GPL-3.0-or-later
# HE-systemless-API installer hook (Systemless Overlay/Bind Mount API + Zygisk API v4 + hyos_runtime)

SKIPUNZIP=0

ui_print "- Installing HE-systemless-API"

if [ "$ARCH" != "arm64" ]; then
  abort "! Unsupported architecture: $ARCH (arm64-v8a required)"
fi

if [ -z "$API" ] || [ "$API" -lt 35 ]; then
  abort "! Unsupported Android API level: ${API:-unknown} (Android 15 / API 35+ required)"
fi

if [ "${KSU:-false}" = "true" ]; then
  ui_print "- Detected KernelSU environment (KSU_VER=${KSU_VER:-unknown})"
elif [ "${APATCH:-false}" = "true" ]; then
  ui_print "- Detected APatch environment"
elif [ -n "${MAGISK_VER:-}" ]; then
  ui_print "- Detected Magisk environment ($MAGISK_VER)"
else
  ui_print "! Warning: KernelSU environment variable not set"
fi

if [ -d "/data/adb/modules/zygisksu" ]; then
  ui_print "- Detected Zygisk Next module (hyos_runtime supported)"
elif [ -d "/data/adb/modules/rezygisk" ]; then
  ui_print "- Detected ReZygisk module"
else
  ui_print "! Note: Ensure Zygisk Next or ReZygisk is installed and enabled in KernelSU"
fi

if [ -d "/data/adb/modules/he_zygisk" ]; then
  ui_print "- Detected legacy module he_zygisk; disabling and scheduling removal on next reboot"
  touch "/data/adb/modules/he_zygisk/disable" 2>/dev/null || true
  touch "/data/adb/modules/he_zygisk/remove" 2>/dev/null || true
fi

mkdir -p /data/system/hyper_enhanced/systemless_api/mounts.d
chmod 0755 /data/system/hyper_enhanced
chmod 0755 /data/system/hyper_enhanced/systemless_api
chmod 0755 /data/system/hyper_enhanced/systemless_api/mounts.d

set_perm_recursive "$MODPATH" 0 0 0755 0644
set_perm "$MODPATH/zygisk/arm64-v8a.so" 0 0 0755
set_perm "$MODPATH/lib/arm64-v8a/libhe_zygisk_zn.so" 0 0 0755
set_perm "$MODPATH/zn_modules.txt" 0 0 0644
set_perm "$MODPATH/post-fs-data.sh" 0 0 0755
set_perm "$MODPATH/service.sh" 0 0 0755
set_perm "$MODPATH/systemless_mount.sh" 0 0 0755

ui_print "- Installed Systemless Mount API, zygisk/arm64-v8a.so, and lib/arm64-v8a/libhe_zygisk_zn.so"
ui_print "- Reboot to activate HE-systemless-API"
