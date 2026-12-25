#!/system/bin/sh

rm -f /data/adb/post-fs-data.d/hyper_enhanced_hma.sh
rm -f /data/adb/post-mount.d/hyper_enhanced_hma.sh
rm -f /data/adb/boot-completed.d/hyper_enhanced_hma.sh

rmdir /data/adb/post-fs-data.d 2>/dev/null || true
rmdir /data/adb/post-mount.d 2>/dev/null || true
rmdir /data/adb/boot-completed.d 2>/dev/null || true

true
