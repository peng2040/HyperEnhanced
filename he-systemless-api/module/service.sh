#!/system/bin/sh
# SPDX-License-Identifier: GPL-3.0-or-later
# Minimal non-blocking late_start service hook: verifies runtime API permissions.

SYS_DIR="/data/system/hyper_enhanced"
API_DIR="$SYS_DIR/systemless_api"
MOUNTS_DIR="$API_DIR/mounts.d"

if [ ! -d "$SYS_DIR" ]; then
  mkdir -p "$SYS_DIR" 2>/dev/null || exit 0
fi

mkdir -p "$API_DIR" "$MOUNTS_DIR" 2>/dev/null || true
chmod 0755 "$SYS_DIR" "$API_DIR" "$MOUNTS_DIR" 2>/dev/null || true

if [ -f "$SYS_DIR/hook_config.json" ]; then
  chmod 0644 "$SYS_DIR/hook_config.json" 2>/dev/null || true
fi

if [ -f "$SYS_DIR/zygisk_status.json" ]; then
  chmod 0644 "$SYS_DIR/zygisk_status.json" 2>/dev/null || true
fi

if [ -f "$API_DIR/mount_status.json" ]; then
  chmod 0644 "$API_DIR/mount_status.json" 2>/dev/null || true
fi

exit 0
