#!/system/bin/sh

set -e

MODDIR=/data/adb/modules/hyper_enhanced_hma_zygisk
ACTION="$MODDIR/action.sh"
ACTION_BAK="$MODDIR/action.sh.bak"
DISABLE="$MODDIR/disable"

cp "$MODDIR/module.prop.bak" "$MODDIR/module.prop"

if [ -f "$DISABLE" ]; then
    if [ -f "$ACTION" ] && [ ! -f "$ACTION_BAK" ]; then
        mv "$ACTION" "$ACTION_BAK"
    fi
else
    if [ -f "$ACTION_BAK" ] && [ ! -f "$ACTION" ]; then
        mv "$ACTION_BAK" "$ACTION"
    fi

    (
        sleep 5

        try=1
        while [ "$try" -le 10 ]; do
            STATUS_FILE=$(printf '%s' /data/misc/hyper_enhanced_hma_*/status.json)
            [ -n "$STATUS_FILE" ] && [ -s "$STATUS_FILE" ] && break
            sleep 1
            try=$((try + 1))
        done

        sh "$MODDIR/update_desc.sh"
    ) &
fi

true
