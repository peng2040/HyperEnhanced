#!/usr/bin/env sh
# SPDX-License-Identifier: GPL-3.0-or-later
# HyperEnhanced CLI PC Thin Forwarder (POSIX sh)
#
# Forwards commands to on-device `/system/bin/hectl` via `adb shell`, preserving exit codes (0..5).
# Falls back to basic online `content call` when the KernelSU Zygisk module is not yet installed.

set -eu

if ! command -v adb >/dev/null 2>&1; then
  printf 'error[1]: adb not found in PATH. Install Android Platform-Tools first.\n' >&2
  exit 1
fi

adb_cmd() {
  if [ -n "${ANDROID_SERIAL:-}" ]; then
    adb -s "$ANDROID_SERIAL" "$@"
  elif [ -n "${HECTL_SERIAL:-}" ]; then
    adb -s "$HECTL_SERIAL" "$@"
  else
    adb "$@"
  fi
}

quote_posix() {
  printf "'%s'" "$(printf '%s' "$1" | sed "s/'/'\\\\''/g")"
}

if [ "$#" -eq 0 ]; then
  set -- --help
fi

if ! adb_cmd get-state >/dev/null 2>&1; then
  printf 'error[4]: No connected Android device found via adb.\n' >&2
  exit 4
fi

if adb_cmd shell '[ -x /system/bin/hectl ]' >/dev/null 2>&1; then
  cmd="/system/bin/hectl"
  for arg in "$@"; do
    cmd="$cmd $(quote_posix "$arg")"
  done
  adb_cmd shell "$cmd"
  exit $?
fi

printf 'warn: /system/bin/hectl is not installed on the connected device.\n' >&2
printf 'hint: Flash APKS/HyperEnhanced-Zygisk-<channel>.zip in KernelSU and reboot.\n' >&2

for arg in "$@"; do
  if [ "$arg" = "--offline" ]; then
    printf 'error[4]: --offline mode requires on-device /system/bin/hectl (KernelSU Zygisk module).\n' >&2
    exit 4
  fi
done

first="$1"
case "$first" in
  exec|shell|sh|su|cmd|eval|raw)
    printf 'error[3]: Policy denied (-403): arbitrary shell execution is strictly forbidden.\n' >&2
    exit 3
    ;;
  -h|--help)
    printf 'PC thin forwarder for HyperEnhanced hectl (device binary missing).\n'
    printf 'Supported fallback online commands without module: health, audit, config dump, switch list, diag bundle.\n'
    exit 0
    ;;
  health|status)
    adb_cmd shell "content call --uri content://com.hyper.enhanced.debug --method health --extra source:s:hectl-pc"
    exit $?
    ;;
  audit)
    adb_cmd shell "content call --uri content://com.hyper.enhanced.debug --method audit.list --extra source:s:hectl-pc"
    exit $?
    ;;
  config)
    if [ "${2:-}" = "dump" ]; then
      adb_cmd shell "content call --uri content://com.hyper.enhanced.debug --method config.dump --extra source:s:hectl-pc"
      exit $?
    fi
    ;;
  switch)
    if [ "${2:-}" = "list" ]; then
      adb_cmd shell "content call --uri content://com.hyper.enhanced.debug --method switch.list --extra source:s:hectl-pc"
      exit $?
    fi
    ;;
  diag)
    if [ "${2:-}" = "bundle" ]; then
      adb_cmd shell "content call --uri content://com.hyper.enhanced.debug --method diag.bundle --extra source:s:hectl-pc --extra format:s:json"
      exit $?
    fi
    ;;
esac

printf "error[4]: Command '%s' requires on-device /system/bin/hectl. Flash APKS/HyperEnhanced-Zygisk-*.zip first.\n" "$first" >&2
exit 4
