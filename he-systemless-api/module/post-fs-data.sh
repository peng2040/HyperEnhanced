#!/system/bin/sh
# SPDX-License-Identifier: GPL-3.0-or-later
# Minimal non-blocking post-fs-data hook:
#   1. Ensures /data/system/hyper_enhanced and systemless_api directories exist.
#   2. Runs declarative overlayfs / bind mounts before class late_start daemons.

MODDIR=${0%/*}
SYS_DIR="/data/system/hyper_enhanced"
API_DIR="$SYS_DIR/systemless_api"
MOUNTS_DIR="$API_DIR/mounts.d"

mkdir -p "$SYS_DIR" "$API_DIR" "$MOUNTS_DIR" 2>/dev/null || exit 0
chmod 0755 "$SYS_DIR" "$API_DIR" "$MOUNTS_DIR" 2>/dev/null || true

if [ -f "$SYS_DIR/zygisk_status.json" ]; then
  chmod 0644 "$SYS_DIR/zygisk_status.json" 2>/dev/null || true
fi

if [ -f "$MODDIR/systemless_mount.sh" ]; then
  sh "$MODDIR/systemless_mount.sh" apply >/dev/null 2>&1 || true
fi

exit 0
