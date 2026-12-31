#!/system/bin/sh
# SPDX-License-Identifier: GPL-3.0-or-later
# HE-systemless-API declarative overlayfs / bind-mount engine.
# Pure POSIX /system/bin/sh: zero eval, strict allowlist validation, lock-guarded.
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
LOCK_DIR="$API_DIR/.mount.lock"
STATUS_FILE="$API_DIR/mount_status.json"
STATUS_TMP="$API_DIR/mount_status.json.$$.tmp"
MODULE_ID="he_systemless_api"
TMPFS_ERR=""
LOCK_HELD="0"

ACTION="${1:-apply}"
ARG_ID="${2:-}"

CR=$(printf '\r')
TAB=$(printf '\t')

ensure_dirs() {
  mkdir -p "$SYS_DIR" "$API_DIR" "$MOUNTS_DIR" 2>/dev/null || return 1
  chmod 0755 "$SYS_DIR" "$API_DIR" "$MOUNTS_DIR" 2>/dev/null || true
  return 0
}

release_lock() {
  if [ "$LOCK_HELD" = "1" ]; then
    rm -f "$LOCK_DIR/pid" 2>/dev/null || true
    rmdir "$LOCK_DIR" 2>/dev/null || true
    LOCK_HELD="0"
  fi
  rm -f "$STATUS_TMP" 2>/dev/null || true
}

acquire_lock() {
  _tries=0
  while [ "$_tries" -lt 25 ]; do
    if mkdir "$LOCK_DIR" 2>/dev/null; then
      printf '%s\n' "$$" > "$LOCK_DIR/pid" 2>/dev/null || true
      LOCK_HELD="1"
      return 0
    fi
    if [ -f "$LOCK_DIR/pid" ]; then
      _holder=$(cat "$LOCK_DIR/pid" 2>/dev/null | tr -d '[:space:]')
      case "$_holder" in
        ""|*[!0-9]*) ;;
        *)
          if ! kill -0 "$_holder" 2>/dev/null; then
            rm -f "$LOCK_DIR/pid" 2>/dev/null || true
            rmdir "$LOCK_DIR" 2>/dev/null || true
            continue
          fi
          ;;
      esac
    fi
    _tries=$((_tries + 1))
    sleep 0.1 2>/dev/null || sleep 1
  done
  return 1
}

trap 'release_lock' EXIT INT TERM

json_escape() {
  # Escape backslashes, double quotes, literal tabs, and newlines for safe JSON output.
  printf '%s' "$1" | sed -e 's/\\/\\\\/g' -e 's/"/\\"/g' -e "s/$TAB/\\\\t/g" | tr '\n\r' '  '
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
  # Strict allowlist: reject empty, '..', commas (mount -o injection), whitespace, wildcards, shell metachars.
  case "$1" in
    ""|*".."*|*[!A-Za-z0-9_./-]*) return 0 ;;
  esac
  return 1
}

is_not_symlink_and_under() {
  _p="$1"
  _prefix="$2"
  [ ! -L "$_p" ] || return 1
  if command -v realpath >/dev/null 2>&1 && [ -e "$_p" ]; then
    _rp=$(realpath "$_p" 2>/dev/null) || return 1
    case "$_rp" in
      "$_prefix"?*) return 0 ;;
      *) return 1 ;;
    esac
  fi
  case "$_p" in
    "$_prefix"?*) return 0 ;;
    *) return 1 ;;
  esac
}

is_allowed_target() {
  _t="$1"
  has_bad_path_chars "$_t" && return 1
  case "$_t" in
    /mnt/vendor/persist/?*) is_not_symlink_and_under "$_t" "/mnt/vendor/persist/" ;;
    /system/?*) is_not_symlink_and_under "$_t" "/system/" ;;
    /vendor/?*) is_not_symlink_and_under "$_t" "/vendor/" ;;
    /odm/?*) is_not_symlink_and_under "$_t" "/odm/" ;;
    /product/?*) is_not_symlink_and_under "$_t" "/product/" ;;
    /system_ext/?*) is_not_symlink_and_under "$_t" "/system_ext/" ;;
    *) return 1 ;;
  esac
}

is_allowed_data_path() {
  _p="$1"
  has_bad_path_chars "$_p" && return 1
  is_not_symlink_and_under "$_p" "/data/system/hyper_enhanced/"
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

is_safe_verify_file() {
  _f="$1"
  [ -z "$_f" ] && return 0
  case "$_f" in
    *".."*|*[!A-Za-z0-9._-]*) return 1 ;;
    *) return 0 ;;
  esac
}

is_target_mounted() {
  _t="$1"
  awk -v tgt="$_t" '$2 == tgt { found=1 } END { exit (found ? 0 : 1) }' /proc/mounts 2>/dev/null
}

get_top_fstype() {
  _t="$1"
  awk -v tgt="$_t" '$2 == tgt { fs=$3 } END { if (fs != "") print fs }' /proc/mounts 2>/dev/null
}

is_overlay_mounted() {
  [ "$(get_top_fstype "$1")" = "overlay" ]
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

  if [ "$(get_top_fstype "$TMPFS_MNT")" = "tmpfs" ]; then
    return 0
  fi

  _mnt_err=$(mount -t tmpfs -o "size=$TMPFS_SIZE,mode=0755" tmpfs "$TMPFS_MNT" 2>&1)
  _mnt_rc=$?
  if [ "$_mnt_rc" -ne 0 ] || [ "$(get_top_fstype "$TMPFS_MNT")" != "tmpfs" ]; then
    TMPFS_ERR="failed to mount tmpfs at $TMPFS_MNT: rc=$_mnt_rc $_mnt_err"
    return 1
  fi
  return 0
}

copy_dir_mode() {
  _ref="$1"
  _dst="$2"
  _m=$(stat -c %a "$_ref" 2>/dev/null || echo "")
  case "$_m" in
    [0-7][0-7][0-7]|[0-7][0-7][0-7][0-7]) chmod "$_m" "$_dst" 2>/dev/null || true ;;
    *) chmod 0755 "$_dst" 2>/dev/null || true ;;
  esac
}

copy_regular_tree() {
  # Copy regular directories and regular files only (skip overlayfs 0,0 whiteout char devices
  # and avoid copying tmpfs temporary SELinux / trusted.overlay.* xattrs).
  _src="$1"
  _dst="$2"
  _preserve_mode="$3"
  mkdir -p "$_dst" || return 1

  (
    cd "$_src" || exit 1
    find . -mindepth 1 \( -type d -o -type f \) -print | while IFS= read -r _rel; do
      _rel="${_rel#./}"
      [ -n "$_rel" ] || continue
      if [ -d "$_src/$_rel" ]; then
        mkdir -p "$_dst/$_rel" || exit 1
        if [ "$_preserve_mode" = "1" ]; then
          _m=$(stat -c %a "$_src/$_rel" 2>/dev/null || echo "")
          [ -n "$_m" ] && chmod "$_m" "$_dst/$_rel" 2>/dev/null || true
        fi
      elif [ -f "$_src/$_rel" ] && [ ! -L "$_src/$_rel" ]; then
        _parent=$(dirname "$_dst/$_rel")
        mkdir -p "$_parent" || exit 1
        cp -f "$_src/$_rel" "$_dst/$_rel" || exit 1
        if [ "$_preserve_mode" = "1" ]; then
          _m=$(stat -c %a "$_src/$_rel" 2>/dev/null || echo "")
          [ -n "$_m" ] && chmod "$_m" "$_dst/$_rel" 2>/dev/null || true
        fi
      fi
    done
  )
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
  _payload="{\"moduleId\":\"$MODULE_ID\",\"ts\":$_ts,\"total\":$ENTRY_COUNT,\"activeCount\":$ACTIVE_COUNT,\"mounts\":[$ENTRIES_JSON]}"
  printf '%s\n' "$_payload" > "$STATUS_TMP" 2>/dev/null || return 1
  chmod 0644 "$STATUS_TMP" 2>/dev/null || true
  mv -f "$STATUS_TMP" "$STATUS_FILE" 2>/dev/null || return 1
  return 0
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
  if is_allowed_target "$R_TARGET"; then
    if [ "$R_MODE" = "overlay" ]; then
      if is_overlay_mounted "$R_TARGET"; then
        append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "$_en" "true" "mounted" "" "overlay"
        return 0
      fi
    elif [ "$R_MODE" = "bind" ] || [ "$R_MODE" = "tmpfs_bind" ]; then
      if is_target_mounted "$R_TARGET"; then
        _fs=$(get_top_fstype "$R_TARGET")
        append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "$_en" "true" "mounted" "" "$_fs"
        return 0
      fi
    fi
  fi
  append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "$_en" "false" "unmounted" "" ""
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

  if [ -z "$R_ID" ] || ! is_safe_id "$R_ID"; then
    append_entry_json "$_base" "$R_MODE" "$R_TARGET" "false" "false" "invalid_config" "invalid or missing ID" ""
    return 0
  fi

  if [ "$R_ENABLED" != "1" ]; then
    _act="false"
    _fs=""
    if is_allowed_target "$R_TARGET"; then
      if [ "$R_MODE" = "overlay" ] && is_overlay_mounted "$R_TARGET"; then
        _act="true"; _fs="overlay"
      elif { [ "$R_MODE" = "bind" ] || [ "$R_MODE" = "tmpfs_bind" ]; } && is_target_mounted "$R_TARGET"; then
        _act="true"; _fs=$(get_top_fstype "$R_TARGET")
      fi
    fi
    append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "false" "$_act" "disabled" "" "$_fs"
    return 0
  fi

  if [ "$R_MODE" != "overlay" ] && [ "$R_MODE" != "bind" ] && [ "$R_MODE" != "tmpfs_bind" ]; then
    append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "invalid_config" "unsupported MODE" ""
    return 0
  fi

  if ! is_allowed_target "$R_TARGET"; then
    append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "rejected" "TARGET not in allowlist or is symlink" ""
    return 0
  fi

  if ! is_safe_owner "$R_OWNER" || ! is_safe_secontext "$R_SECONTEXT"; then
    append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "invalid_config" "invalid OWNER or SECONTEXT" ""
    return 0
  fi

  if ! is_safe_verify_file "$R_VERIFY_FILE"; then
    append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "invalid_config" "invalid VERIFY_FILE" ""
    return 0
  fi

  if [ ! -e "$R_TARGET" ]; then
    append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "missing_target" "TARGET does not exist" ""
    return 0
  fi

  if [ "$R_MODE" = "overlay" ]; then
    if is_overlay_mounted "$R_TARGET"; then
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "true" "already_mounted" "" "overlay"
      return 0
    fi
    if ! overlay_supported; then
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "unsupported" "kernel overlayfs unavailable" ""
      return 0
    fi
    if [ ! -d "$R_TARGET" ]; then
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "invalid_config" "overlay TARGET must be a directory" ""
      return 0
    fi
    if ! is_allowed_data_path "$R_UPPER"; then
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "rejected" "UPPER not under $SYS_DIR or is symlink" ""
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

    if [ -n "$R_VERIFY_FILE" ]; then
      if [ -e "$R_UPPER/$R_VERIFY_FILE" ] && [ ! -s "$R_UPPER/$R_VERIFY_FILE" ]; then
        append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "verify_failed" "UPPER VERIFY_FILE is empty/corrupt" ""
        return 0
      fi
      if [ ! -s "$R_UPPER/$R_VERIFY_FILE" ] && [ ! -s "$R_TARGET/$R_VERIFY_FILE" ]; then
        append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "verify_failed" "VERIFY_FILE missing or empty" ""
        return 0
      fi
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
    copy_dir_mode "$R_TARGET" "$_rt_upper"
    chmod 0755 "$_rt_work" 2>/dev/null || true

    if [ -n "$(ls -A "$R_UPPER" 2>/dev/null)" ]; then
      if ! copy_regular_tree "$R_UPPER" "$_rt_upper" "1"; then
        rm -rf "$_rt_root" 2>/dev/null || true
        append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "error" "failed to seed tmpfs upper from UPPER" ""
        return 0
      fi
    fi

    if [ -n "$R_OWNER" ]; then
      chown -R "$R_OWNER" "$_rt_upper" "$_rt_work" 2>/dev/null || true
    fi
    if [ -n "$R_SECONTEXT" ]; then
      chcon -R "$R_SECONTEXT" "$_rt_upper" "$_rt_work" 2>/dev/null || true
    fi

    _err_out=$(mount -t overlay overlay -o "lowerdir=$R_TARGET,upperdir=$_rt_upper,workdir=$_rt_work" "$R_TARGET" 2>&1)
    _rc=$?
    if [ "$_rc" -eq 0 ] && is_overlay_mounted "$R_TARGET"; then
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "true" "mounted" "" "overlay"
    else
      rm -rf "$_rt_root" 2>/dev/null || true
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "mount_failed" "rc=$_rc $_err_out" ""
    fi
  elif [ "$R_MODE" = "tmpfs_bind" ]; then
    if is_target_mounted "$R_TARGET"; then
      _fs=$(get_top_fstype "$R_TARGET")
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "true" "already_mounted" "" "$_fs"
      return 0
    fi
    if [ ! -d "$R_TARGET" ]; then
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "invalid_config" "tmpfs_bind TARGET must be a directory" ""
      return 0
    fi
    if ! is_allowed_data_path "$R_UPPER"; then
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "rejected" "UPPER not under $SYS_DIR or is symlink" ""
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
    if [ -n "$R_VERIFY_FILE" ]; then
      if [ -e "$R_UPPER/$R_VERIFY_FILE" ] && [ ! -s "$R_UPPER/$R_VERIFY_FILE" ]; then
        append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "verify_failed" "UPPER VERIFY_FILE is empty/corrupt" ""
        return 0
      fi
      if [ ! -s "$R_UPPER/$R_VERIFY_FILE" ] && [ ! -s "$R_TARGET/$R_VERIFY_FILE" ]; then
        append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "verify_failed" "VERIFY_FILE missing or empty" ""
        return 0
      fi
    fi

    if ! ensure_overlay_tmpfs; then
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "tmpfs_mount_failed" "$TMPFS_ERR" ""
      return 0
    fi

    _rt_root="$TMPFS_MNT/$R_ID"
    _rt_bind="$_rt_root/bind"
    rm -rf "$_rt_root" 2>/dev/null || true
    mkdir -p "$_rt_bind" 2>/dev/null || {
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "error" "failed to create tmpfs bind dir" ""
      return 0
    }
    if ! copy_regular_tree "$R_TARGET" "$_rt_bind" "1"; then
      rm -rf "$_rt_root" 2>/dev/null || true
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "error" "failed to seed tmpfs bind from TARGET" ""
      return 0
    fi
    if [ -n "$(ls -A "$R_UPPER" 2>/dev/null)" ]; then
      if ! copy_regular_tree "$R_UPPER" "$_rt_bind" "1"; then
        rm -rf "$_rt_root" 2>/dev/null || true
        append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "error" "failed to apply UPPER onto tmpfs bind" ""
        return 0
      fi
    fi
    copy_dir_mode "$R_TARGET" "$_rt_bind"
    if [ -n "$R_OWNER" ]; then
      chown -R "$R_OWNER" "$_rt_bind" 2>/dev/null || true
    fi
    if [ -n "$R_SECONTEXT" ]; then
      chcon -R "$R_SECONTEXT" "$_rt_bind" 2>/dev/null || true
    fi

    _err_out=$(mount --bind "$_rt_bind" "$R_TARGET" 2>&1)
    _rc=$?
    if [ "$_rc" -eq 0 ] && is_target_mounted "$R_TARGET"; then
      _fs=$(get_top_fstype "$R_TARGET")
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "true" "mounted" "" "$_fs"
    else
      rm -rf "$_rt_root" 2>/dev/null || true
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "mount_failed" "rc=$_rc $_err_out" ""
    fi
  else
    # MODE=bind
    if is_target_mounted "$R_TARGET"; then
      _fs=$(get_top_fstype "$R_TARGET")
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "true" "already_mounted" "" "$_fs"
      return 0
    fi
    if ! is_allowed_data_path "$R_SRC"; then
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "rejected" "SRC not under $SYS_DIR or is symlink" ""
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
      _fs=$(get_top_fstype "$R_TARGET")
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "true" "mounted" "" "$_fs"
    else
      append_entry_json "$R_ID" "$R_MODE" "$R_TARGET" "true" "false" "mount_failed" "rc=$_rc $_err_out" ""
    fi
  fi
}

ensure_dirs || exit 0
if ! acquire_lock; then
  echo "ERROR: lock busy" >&2
  exit 75
fi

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
    if [ "$R_MODE" = "overlay" ]; then
      _rt_src="$TMPFS_MNT/$R_ID/upper"
    elif [ "$R_MODE" = "tmpfs_bind" ]; then
      _rt_src="$TMPFS_MNT/$R_ID/bind"
    else
      echo "ERROR: sync only applies to overlay or tmpfs_bind rules" >&2
      exit 5
    fi
    if ! is_allowed_data_path "$R_UPPER"; then
      echo "ERROR: UPPER not under $SYS_DIR or is symlink" >&2
      exit 6
    fi
    if [ ! -d "$_rt_src" ]; then
      echo "ERROR: runtime tmpfs dir not found for $R_ID" >&2
      exit 7
    fi
    _stage="${R_UPPER}.sync.$$"
    _old="${R_UPPER}.old.$$"
    rm -rf "$_stage" "$_old" 2>/dev/null || true
    mkdir -p "$(dirname "$R_UPPER")" "$_stage" || exit 8
    chmod 0755 "$_stage" 2>/dev/null || true
    if ! copy_regular_tree "$_rt_src" "$_stage" "1"; then
      rm -rf "$_stage" 2>/dev/null || true
      echo "ERROR: failed to copy regular overlay files" >&2
      exit 9
    fi
    if [ -d "$R_UPPER" ]; then
      mv "$R_UPPER" "$_old" || {
        rm -rf "$_stage" 2>/dev/null || true
        exit 10
      }
    fi
    if ! mv "$_stage" "$R_UPPER"; then
      [ -d "$_old" ] && mv "$_old" "$R_UPPER" 2>/dev/null || true
      rm -rf "$_stage" 2>/dev/null || true
      exit 11
    fi
    rm -rf "$_old" 2>/dev/null || true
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
      echo "ERROR: target not in allowlist or is symlink" >&2
      exit 5
    fi
    if [ "$R_MODE" = "overlay" ]; then
      if is_overlay_mounted "$R_TARGET"; then
        umount "$R_TARGET" || exit 6
      fi
      rm -rf "$TMPFS_MNT/$R_ID" 2>/dev/null || true
    elif [ "$R_MODE" = "tmpfs_bind" ]; then
      if is_target_mounted "$R_TARGET"; then
        umount "$R_TARGET" || exit 6
      fi
      rm -rf "$TMPFS_MNT/$R_ID" 2>/dev/null || true
    else
      if is_target_mounted "$R_TARGET"; then
        umount "$R_TARGET" || exit 6
      fi
    fi
    refresh_status
    ;;
  *)
    echo "Usage: $0 {apply|status|sync <rule_id>|umount <rule_id>}" >&2
    exit 1
    ;;
esac

exit 0
