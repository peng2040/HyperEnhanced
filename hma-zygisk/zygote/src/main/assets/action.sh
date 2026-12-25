#!/system/bin/sh

MODDIR="${0%/*}"
PKG=com.hyper.enhanced
ACTIVITY=com.hyper.enhanced.MainActivity

sh "$MODDIR/update_desc.sh"
echo "- Updated module status"
echo "- Launching HyperEnhanced manager on user 0"
am start -n "$PKG/$ACTIVITY" --user 0
