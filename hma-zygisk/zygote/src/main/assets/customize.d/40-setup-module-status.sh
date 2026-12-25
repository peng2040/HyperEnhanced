#!/system/bin/sh

mkdir -p /data/adb/boot-completed.d

cp "$MODPATH"/hyper_enhanced_hma.sh /data/adb/boot-completed.d/hyper_enhanced_hma.sh

chmod +x /data/adb/boot-completed.d/hyper_enhanced_hma.sh

rm -f "/data/adb/post-fs-data.d/hyper_enhanced_hma.sh" "/data/adb/post-mount.d/hyper_enhanced_hma.sh"

cp "$MODPATH/module.prop" "$MODPATH/module.prop.bak"
