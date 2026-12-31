#!/system/bin/sh
# SPDX-License-Identifier: GPL-3.0-or-later
# HE-systemless-API declarative overlayfs / bind-mount engine.
# Pure POSIX /system/bin/sh: zero eval, strict key/path/context allowlist validation.
# Uses a lightweight tmpfs staging layer for overlayfs upperdir/workdir so true kernel
# overlayfs CoW works on Android f2fs(casefold) /data without loop-device SELinux denials.
#
# Usage:
#   sh systemless_mount.sh apply
#   sh systemless_mount.sh sync <rule_id>
#   sh systemless_mount.sh umount <rule_id>
#   sh systemless_mount.sh status

SYS_DIR="/data/system/hyper_enhanced"
API_DIR="$SYS_DIR/systemless_api"
MOUNTS_DIR="$API_DIR/mounts.d"
TMPFS_MNT="$API_DIR/overlay_tmpfs"
TMPFS_SIZE="32M"
STATUS_FILE="$API_DIR/mount_status.json"
STATUS_TMP="$API_DIR/mount_status.json.tmp"
MODULE_ID="he_systemless_api"
TMPFS_ERR=""

ACTION="${1:-apply}"
ARG_ID="${2:-}"

CR=$(printf '\r')

ensure_dirs() {
  mkdir -p "$SYS_DIR" "$API_DIR" "$MOUNTS_DIR" 2>/dev/null || return 1
  chmod 0755 "$SYS_DIR" "$API_DIR" "$MOUNTS_DIR" 2>/dev/null || true
  return 0
}

json_escape() {
  # Escape backslashes, double quotes, tabs, and newlines for safe JSON output.
  printf '%s' "$1" | sed -e 's/\\/\\\\/g' -e 's/"/\\"/g' -e 's/\t/\\t/g' | tr '\n\r' '  '
}

now_ms() {
  if date +%s%3N >/dev/null 2>&1; then
    _ts=$(date +%s%3N)
    case "$_ts" in
      *[!0-9]*|"") echo "$(date +%s)000" ;;
      *) echo "$_ts" ;;
    esac
  else
    echo "$(date +%s)000"
  fi
}

is_safe_id() {
  _v="$1"
  [ -n "$_v" ] || return 1
  [ "${#_v}" -le 64 ] || return 1
  case "$_v" in
    *[!A-Za-z0-9_-]*) return 1 ;;
  esac
  return 0
}

has_bad_path_chars() {
  case "$1" in
    ""|*".."*|*" "*|*"	"*|*"'"*|*'"'*|*"\\"*|*"$"*|*"\`"*|*";"*|*"|"*|*"&"*) return 0 ;;
  esac
  return 1
}

is_allowed_target() {
  _t="$1"
  has_bad_path_chars "$_t" && return 1
  case "$_t" in
    /mnt/vendor/persist/?*|/system/?*|/vendor/?*|/odm/?*|/product/?*|/system_ext/?*) return 0 ;;
    *) return 1 ;;
  esac
}

is_allowed_data_path() {
  _p="$1"
  has_bad_path_chars "$_p" && return 1
  case "$_p" in
    /data/system/hyper_enhanced/?*) return 0 ;;
    *) return 1 ;;
  esac
}

is_safe_owner() {
  _o="$1"
  [ -z "$_o" ] && return 0
  case "$_o" in
    *[!A-Za-z0-9_:]*) return 1 ;;
    *:?*)
      case "$_o" in
        :*|*:|*:?*:*) return 1 ;;
        *) return 0 ;;
      esac
      ;;
    *) return 1 ;;
  esac
}

is_safe_secontext() {
  _c="$1"
  [ -z "$_c" ] && return 0
  case "$_c" in
    *[!A-Za-z0-9_:.-]*) return 1 ;;
    *) return 0 ;;
  esac
}

is_target_mounted() {
  _t="$1"
  awk -v tgt="$_t" '$2 == tgt { found=1; exit 0 } END { exit (found ? 0 : 1) }' /proc/mounts 2>/dev/null
}

get_target_fstype() {
  _t="$1"
  awk -v tgt="$_t" '$2 == tgt { fs=$3 } END { if (fs != "") print fs }' /proc/mounts 2>/dev/null
}

overlay_supported() {
  grep -qw "overlay" /proc/filesystems 2>/dev/null
}

ensure_overlay_tmpfs() {
  TMPFS_ERR=""
  mkdir -p "$TMPFS_MNT" 2>/dev/null || {
    TMPFS_ERR="failed to mkdir $TMPFS_MNT"
    return 1
  }
  chmod 0755 "$TMPFS_MNT" 2>/dev/null || true

  if is_target_mounted "$TMPFS_MNT"; then
    return 0
  fi

  _mnt_err=$(mount -t tmpfs -o "size=$TMPFS_SIZE,mode=0755,seclabel" tmpfs "$TMPFS_MNT" 2>&1)
  _mnt_rc=$?
  if [ "$_mnt_rc" -ne 0 ] || ! is_target_mounted "$TMPFS_MNT"; then
    TMPFS_ERR="failed to mount tmpfs at $TMPFS_MNT: rc=$_mnt_rc $_mnt_err"
    return 1
  fi
  return 0
}

reset_rule_vars() {
  R_ID=""
  R_ENABLED="0"
  R_MODE="overlay"
  R_TARGET=""
  R_UPPER=""
  R_WORK=""
  R_SRC=""
  R_OWNER=""
  R_SECONTEXT=""
  R_ALLOW_EMPTY_UPPER="0"
  R_VERIFY_FILE=""
}

parse_conf() {
  _file="$1"
  reset_rule_vars
  [ -f "$_file" ] || return 1

  while IFS= read -r _line || [ -n "$_line" ]; do
    _line="${_line%$CR}"
    case "$_line" in
      ""|"#"*) continue ;;
    esac
    case "$_line" in
      *=*)
        _key="${_line%%=*}"
        _val="${_line#*=}"
        ;;
      *)
        continue
        ;;
    esac
    case "$_key" in
      ID) R_ID="$_val" ;;
      ENABLED) R_ENABLED="$_val" ;;
      MODE) R_MODE="$_val" ;;
      TARGET) R_TARGET="$_val" ;;
      UPPER) R_UPPER="$_val" ;;
      WORK) R_WORK="$_val" ;;
      SRC) R_SRC="$_val" ;;
      OWNER) R_OWNER="$_val" ;;
      SECONTEXT) R_SECONTEXT="$_val" ;;
      ALLOW_EMPTY_UPPER) R_ALLOW_EMPTY_UPPER="$_val" ;;
      VERIFY_FILE) R_VERIFY_FILE="$_val" ;;
      *) ;;
    esac
  done < "$_file"
  return 0
}

ENTRIES_JSON=""
ENTRY_COUNT=0
ACTIVE_COUNT=0

append_entry_json() {
  _id="$1"
  _mode="$2"
  _target="$3"
  _enabled="$4"
  _active="$5"
  _status="$6"
  _err="$7"
  _fstype="$8"

  _eid=$(json_escape "$_id")
  _emode=$(json_escape "$_mode")
  _etarget=$(json_escape "$_target")
  _estatus=$(json_escape "$_status")
  _eerr=$(json_escape "$_err")
  _efs=$(json_escape "$_fstype")

  _item="{\"id\":\"$_eid\",\"mode\":\"$_emode\",\"target\":\"$_etarget\",\"enabled\":$_enabled,\"active\":$_active,\"status\":\"$_estatus\",\"fsType\":\"$_efs\",\"error\":\"$_eerr\"}"
  if [ -z "$ENTRIES_JSON" ]; then
    ENTRIES_JSON="$_item"
  else
    ENTRIES_JSON="$ENTRIES_JSON,$_item"
  fi
  ENTRY_COUNT=$((ENTRY_COUNT + 1))
  if [ "$_active" = "true" ]; then
    ACTIVE_COUNT=$((ACTIVE_COUNT + 1))
  fi
}

write_status_json() {
  _ts=$(now_ms)
  _payload="{\"moduleId\":\"$MODULE_ID\",\"ts\":$_ts,\"total\":$ENTRY_COUNT,\"activeCount\":$ACTIVE_COUNT,\"mounts\":[$ENTRIES_JSON]}\n"
  printf '%b' "$_payload" > "$STATUS_TMP" 2>/dev/null || return 1
  chmod 0644 "$STATUS_TMP" 2>/dev/null || true
  mv -f "$STATUS_TMP" "$STATUS_FILE" 2>/dev/null || return 1
  return 0
}

refresh_status() {
  ENTRIES_JSON=""
  ENTRY_COUNT=0
  ACTIVE_COUNT=0
  for _c in "$MOUNTS_DIR"/*.conf; do
    [ -f "$_c" ] || continue
    inspect_rule_status "$_c"
  done
  write_status_json || true
}

apply_rule() {
  _conf="$1"
  _base=$(basename "$_conf")
  parse_conf "$_conf" || return 0

  if [ -z "$R_ID" ]; then
    append_entry_json "$_base" "$R_MODE" "$R_TARGET" "false" "false" "invalid_config" "missing ID" ""
    return 0
  fi

  if ! is_safe_id "$R_ID"; then
    append_entry_json "$_base" "$R_MODE" "$R_TARGET" "false" "false" "invalid_config" "invalid ID" ""
    return 0
  fi

  if [ "$R_ENABLED" != "1" ]; then
    _fs=$(get_target_fstype "$R_TARGET")
    _act="false"
    [ -n "$_fs" ] && _act="true"
    append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "false" "$_act" "disabled" "" "$_fs"
    return 0
  fi

  if [ "$R_MODE" != "overlay" ] && [ "$R_MODE" != "bind" ]; then
    append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "invalid_config" "unsupported MODE" ""
    return 0
  fi

  if ! is_allowed_target "$R_TARGET"; then
    append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "rejected" "TARGET not in allowlist" ""
    return 0
  fi

  if ! is_safe_owner "$R_OWNER" || ! is_safe_secontext "$R_SECONTEXT"; then
    append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "invalid_config" "invalid OWNER or SECONTEXT" ""
    return 0
  fi

  if [ -n "$R_VERIFY_FILE" ]; then
    case "$R_VERIFY_FILE" in
      *".."*|*"/"*|*" "*|*"'"*|*'"'*)
        append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "invalid_config" "invalid VERIFY_FILE" ""
        return 0
        ;;
    esac
  fi

  if [ ! -e "$R_TARGET" ]; then
    append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "missing_target" "TARGET does not exist" ""
    return 0
  fi

  if is_target_mounted "$R_TARGET"; then
    _fs=$(get_target_fstype "$R_TARGET")
    append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "true" "already_mounted" "" "$_fs"
    return 0
  fi

  if [ "$R_MODE" = "overlay" ]; then
    if ! overlay_supported; then
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "unsupported" "kernel overlayfs unavailable" ""
      return 0
    fi
    if [ ! -d "$R_TARGET" ]; then
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "invalid_config" "overlay TARGET must be a directory" ""
      return 0
    fi
    if ! is_allowed_data_path "$R_UPPER"; then
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "rejected" "UPPER not under $SYS_DIR" ""
      return 0
    fi

    if [ ! -d "$R_UPPER" ]; then
      if [ "$R_ALLOW_EMPTY_UPPER" != "1" ]; then
        append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "missing_upper" "UPPER directory missing" ""
        return 0
      fi
      mkdir -p "$R_UPPER" 2>/dev/null || {
        append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "error" "failed to mkdir UPPER" ""
        return 0
      }
    fi

    if [ "$R_ALLOW_EMPTY_UPPER" != "1" ] && [ -z "$(ls -A "$R_UPPER" 2>/dev/null)" ]; then
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "empty_upper" "UPPER is empty and ALLOW_EMPTY_UPPER!=1" ""
      return 0
    fi

    if [ -n "$R_VERIFY_FILE" ] && [ ! -s "$R_UPPER/$R_VERIFY_FILE" ] && [ ! -s "$R_TARGET/$R_VERIFY_FILE" ]; then
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "verify_failed" "VERIFY_FILE missing or empty" ""
      return 0
    fi

    if ! ensure_overlay_tmpfs; then
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "tmpfs_mount_failed" "$TMPFS_ERR" ""
      return 0
    fi

    _rt_root="$TMPFS_MNT/$R_ID"
    _rt_upper="$_rt_root/upper"
    _rt_work="$_rt_root/work"
    rm -rf "$_rt_root" 2>/dev/null || true
    mkdir -p "$_rt_upper" "$_rt_work" 2>/dev/null || {
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "error" "failed to create tmpfs staging dirs" ""
      return 0
    }

    if [ -n "$(ls -A "$R_UPPER" 2>/dev/null)" ]; then
      cp -a "$R_UPPER/." "$_rt_upper/" 2>/dev/null || {
        rm -rf "$_rt_root" 2>/dev/null || true
        append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "error" "failed to seed tmpfs upper from UPPER" ""
        return 0
      }
    fi

    if [ -n "$R_OWNER" ]; then
      chown -R "$R_OWNER" "$_rt_upper" "$_rt_work" 2>/dev/null || true
    fi
    if [ -n "$R_SECONTEXT" ]; then
      chcon -R "$R_SECONTEXT" "$_rt_upper" "$_rt_work" 2>/dev/null || true
    fi

    _err_out=$(mount -t overlay overlay -o "lowerdir=$R_TARGET,upperdir=$_rt_upper,workdir=$_rt_work" "$R_TARGET" 2>&1)
    _rc=$?
    if [ "$_rc" -eq 0 ] && is_target_mounted "$R_TARGET"; then
      _fs=$(get_target_fstype "$R_TARGET")
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "true" "mounted" "" "$_fs"
    else
      rm -rf "$_rt_root" 2>/dev/null || true
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "mount_failed" "rc=$_rc $_err_out" ""
    fi
  else
    # MODE=bind
    if ! is_allowed_data_path "$R_SRC"; then
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "rejected" "SRC not under $SYS_DIR" ""
      return 0
    fi
    if [ ! -e "$R_SRC" ]; then
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "missing_src" "SRC does not exist" ""
      return 0
    fi
    if [ -n "$R_VERIFY_FILE" ] && [ -d "$R_SRC" ] && [ ! -s "$R_SRC/$R_VERIFY_FILE" ]; then
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "verify_failed" "VERIFY_FILE missing or empty in SRC" ""
      return 0
    fi
    if [ -n "$R_OWNER" ]; then
      chown -R "$R_OWNER" "$R_SRC" 2>/dev/null || true
    fi
    if [ -n "$R_SECONTEXT" ]; then
      chcon -R "$R_SECONTEXT" "$R_SRC" 2>/dev/null || true
    fi

    _err_out=$(mount --bind "$R_SRC" "$R_TARGET" 2>&1)
    _rc=$?
    if [ "$_rc" -eq 0 ] && is_target_mounted "$R_TARGET"; then
      _fs=$(get_target_fstype "$R_TARGET")
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "true" "mounted" "" "$_fs"
    else
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "mount_failed" "rc=$_rc $_err_out" ""
    fi
  fi
}

inspect_rule_status() {
  _conf="$1"
  _base=$(basename "$_conf")
  parse_conf "$_conf" || return 0
  if [ -z "$R_ID" ] || ! is_safe_id "$R_ID"; then
    append_entry_json "$_base" "$R_MODE" "$R_TARGET" "false" "false" "invalid_config" "invalid or missing ID" ""
    return 0
  fi
  _en="false"
  [ "$R_ENABLED" = "1" ] && _en="true"
  if is_allowed_target "$R_TARGET" && is_target_mounted "$R_TARGET"; then
    _fs=$(get_target_fstype "$R_TARGET")
    append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "$_en" "true" "mounted" "" "$_fs"
  else
    append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "$_en" "false" "unmounted" "" ""
  fi
}

ensure_dirs || exit 0

case "$ACTION" in
  apply)
    for _conf in "$MOUNTS_DIR"/*.conf; do
      [ -f "$_conf" ] || continue
      apply_rule "$_conf"
    done
    write_status_json || true
    ;;
  status)
    refresh_status
    ;;
  sync)
    if ! is_safe_id "$ARG_ID"; then
      echo "ERROR: invalid rule id" >&2
      exit 2
    fi
    _conf="$MOUNTS_DIR/$ARG_ID.conf"
    if [ ! -f "$_conf" ]; then
      echo "ERROR: config not found for $ARG_ID" >&2
      exit 3
    fi
    parse_conf "$_conf" || exit 4
    if [ "$R_MODE" != "overlay" ]; then
      echo "ERROR: sync only applies to overlay rules" >&2
      exit 5
    fi
    if ! is_allowed_data_path "$R_UPPER"; then
      echo "ERROR: UPPER not under $SYS_DIR" >&2
      exit 6
    fi
    _rt_upper="$TMPFS_MNT/$R_ID/upper"
    if [ ! -d "$_rt_upper" ]; then
      echo "ERROR: runtime tmpfs upper not found for $R_ID" >&2
      exit 7
    fi
    mkdir -p "$R_UPPER" || exit 8
    cp -a "$_rt_upper/." "$R_UPPER/" || exit 9
    sync
    refresh_status
    ;;
  umount)
    if ! is_safe_id "$ARG_ID"; then
      echo "ERROR: invalid rule id" >&2
      exit 2
    fi
    _conf="$MOUNTS_DIR/$ARG_ID.conf"
    if [ ! -f "$_conf" ]; then
      echo "ERROR: config not found for $ARG_ID" >&2
      exit 3
    fi
    parse_conf "$_conf" || exit 4
    if ! is_allowed_target "$R_TARGET"; then
      echo "ERROR: target not in allowlist" >&2
      exit 5
    fi
    if is_target_mounted "$R_TARGET"; then
      umount "$R_TARGET" || exit 6
    fi
    if [ "$R_MODE" = "overlay" ]; then
      rm -rf "$TMPFS_MNT/$R_ID" 2>/dev/null || true
    fi
    refresh_status
    ;;
  *)
    echo "Usage: $0 {apply|status|sync <rule_id>|umount <rule_id>}" >&2
    exit 1
    ;;
esac

exit 0
