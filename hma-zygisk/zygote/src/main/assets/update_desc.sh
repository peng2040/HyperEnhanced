#!/system/bin/sh

MODDIR="${0%/*}"

ORIG_DESC=$(grep "^description=" "$MODDIR/module.prop.bak" | cut -d= -f2-)
ORIG_DESC_FIX=$(printf '%s\n' "$ORIG_DESC" | sed 's/[&/\]/\\&/g')

STATUS_FILE=$(printf '%s' /data/misc/hyper_enhanced_hma_*/status.json)

echo "Status file: $STATUS_FILE"

if [ -z "$STATUS_FILE" ] || [ ! -s "$STATUS_FILE" ]; then
    MODE="0"
else
    MODE=$(grep -o '"workMode":[0-9]*' $STATUS_FILE | cut -f2 -d:)
fi

case "$MODE" in
    1) STATUS="[OK: System service loaded]" ;;
    2) STATUS="[WARN: Disabled hooks / conflict]" ;;
    3) STATUS="[LOADING]" ;;
    4) STATUS="[ERROR: System service crashed]" ;;
    *) STATUS="[UNKNOWN]" ;;
esac

echo "Detected status: $STATUS"

sed -i "s/^description=.*/description=$STATUS $ORIG_DESC_FIX/" "$MODDIR/module.prop"
