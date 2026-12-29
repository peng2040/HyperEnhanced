#!/usr/bin/env sh
# SPDX-License-Identifier: GPL-3.0-or-later
# HyperEnhanced PC-first CLI thin launcher (POSIX sh)

set -eu

SCRIPT_DIR="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
ENTRY="$SCRIPT_DIR/../tools/hectl/hectl.py"

if [ ! -f "$ENTRY" ]; then
  printf 'error[1]: hectl entry not found: %s\n' "$ENTRY" >&2
  exit 1
fi

export PYTHONIOENCODING=utf-8
if command -v python3 >/dev/null 2>&1; then
  exec python3 "$ENTRY" "$@"
elif command -v python >/dev/null 2>&1; then
  exec python "$ENTRY" "$@"
else
  printf 'error[1]: Python 3 not found in PATH. Install Python 3.9+ first.\n' >&2
  exit 1
fi
