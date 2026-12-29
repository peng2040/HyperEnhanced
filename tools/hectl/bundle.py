# SPDX-License-Identifier: GPL-3.0-or-later
"""Parser for Android `adb shell content call` Bundle output."""

from __future__ import annotations

import json
import re
from dataclasses import dataclass
from typing import Any, Optional

from . import EXIT_DENIED, EXIT_ERROR, EXIT_UNAVAILABLE

_BUNDLE_PREFIX_RE = re.compile(r"Result:\s*Bundle\[\{", re.DOTALL)
_KEY_RE = re.compile(r"([A-Za-z_][A-Za-z0-9_]*)=")
_TOP_KEYS = ("format", "payload", "ok", "ts", "code", "error")


@dataclass
class IpcCallResult:
    ok: bool
    code: int
    format: str
    data: Any
    raw_payload: str = ""
    error: str = ""
    ts: int = 0


def parse_bundle_response(raw_stdout: str, raw_stderr: str = "", returncode: int = 0) -> IpcCallResult:
    combined = (raw_stdout + ("\n" + raw_stderr if raw_stderr else "")).strip()

    if "SecurityException" in combined or "Permission Denial" in combined:
        return IpcCallResult(
            ok=False,
            code=EXIT_DENIED,
            format="json",
            data=None,
            error="IPC 权限被拒绝（需要 android.permission.DUMP 或受控 shell 身份）",
        )
    if (
        "Unknown authority" in combined
        or "No result found" in combined
        or "Could not find provider" in combined
        or "Unable to find" in combined
    ):
        return IpcCallResult(
            ok=False,
            code=EXIT_UNAVAILABLE,
            format="json",
            data=None,
            error="DebugCommandProvider 不可用（可能为 publicStable 包或主应用未安装）",
        )

    match = _BUNDLE_PREFIX_RE.search(raw_stdout)
    if not match:
        if returncode != 0:
            return IpcCallResult(
                ok=False,
                code=EXIT_UNAVAILABLE,
                format="json",
                data=None,
                error=combined or f"content call 失败（exit={returncode}）",
            )
        return IpcCallResult(
            ok=False,
            code=EXIT_ERROR,
            format="json",
            data=None,
            error=combined or "无法识别 content call 返回格式",
        )

    body_start = match.end()
    body_end = raw_stdout.rfind("}]")
    if body_end == -1 or body_end < body_start:
        return IpcCallResult(
            ok=False,
            code=EXIT_ERROR,
            format="json",
            data=None,
            error="Bundle 返回体截断或缺少结束符 '}]'",
        )

    body = raw_stdout[body_start:body_end]
    fields = _split_bundle_fields(body)

    fmt = fields.get("format", "json").strip()
    ok_raw = fields.get("ok", "").strip().lower()
    code_raw = fields.get("code", "").strip()
    ts_raw = fields.get("ts", "0").strip()
    raw_payload = fields.get("payload", "")
    raw_error = fields.get("error", "")

    ts = int(ts_raw) if ts_raw.isdigit() else 0
    ok = ok_raw == "true"
    try:
        code = int(code_raw) if code_raw else (0 if ok else EXIT_ERROR)
    except ValueError:
        code = 0 if ok else EXIT_ERROR

    parsed_payload: Any = raw_payload
    if fmt == "json" and raw_payload.strip():
        try:
            parsed_payload = json.loads(raw_payload)
        except json.JSONDecodeError:
            parsed_payload = raw_payload

    err_msg = ""
    if not ok:
        err_msg = _extract_error_message(parsed_payload, raw_error)

    return IpcCallResult(
        ok=ok,
        code=code,
        format=fmt,
        data=parsed_payload,
        raw_payload=raw_payload,
        error=err_msg,
        ts=ts,
    )


def _extract_error_message(parsed_payload: Any, raw_error: str) -> str:
    if isinstance(parsed_payload, dict):
        for k in ("error", "hint", "message"):
            v = parsed_payload.get(k)
            if isinstance(v, str) and v.strip():
                return v.strip()
    if raw_error.strip():
        try:
            err_obj = json.loads(raw_error)
            if isinstance(err_obj, dict):
                for k in ("error", "hint", "message"):
                    v = err_obj.get(k)
                    if isinstance(v, str) and v.strip():
                        return v.strip()
        except json.JSONDecodeError:
            return raw_error.strip()
    return str(parsed_payload).strip() if parsed_payload else "未知 IPC 错误"


def _split_bundle_fields(body: str) -> dict[str, str]:
    """Extract known top-level Bundle keys safely even when values contain commas, JSON, or multiline text."""
    # Find candidate positions for ", <key>=" (or start of body "<key>=") outside JSON quotes/braces.
    positions: list[tuple[int, int, str]] = []
    i = 0
    n = len(body)
    brace_depth = 0
    bracket_depth = 0
    in_string = False
    escaped = False

    def match_key_at(pos: int) -> Optional[tuple[int, str]]:
        m = _KEY_RE.match(body, pos)
        if m and m.group(1) in _TOP_KEYS:
            return m.end(), m.group(1)
        return None

    first = match_key_at(0)
    if first:
        positions.append((0, first[0], first[1]))
        i = first[0]

    while i < n:
        ch = body[i]
        if in_string:
            if escaped:
                escaped = False
            elif ch == "\\":
                escaped = True
            elif ch == '"':
                in_string = False
            i += 1
            continue

        if ch == '"':
            in_string = True
            i += 1
            continue
        if ch == "{":
            brace_depth += 1
            i += 1
            continue
        if ch == "}":
            if brace_depth > 0:
                brace_depth -= 1
            i += 1
            continue
        if ch == "[":
            bracket_depth += 1
            i += 1
            continue
        if ch == "]":
            if bracket_depth > 0:
                bracket_depth -= 1
            i += 1
            continue

        if ch == "," and brace_depth == 0 and bracket_depth == 0:
            j = i + 1
            while j < n and body[j] in (" ", "\t"):
                j += 1
            cand = match_key_at(j)
            if cand:
                positions.append((i, cand[0], cand[1]))
                i = cand[0]
                continue
        i += 1

    # Fallback: if a multiline markdown payload contained unmatched quotes/brackets,
    # also locate trailing `, ok=true|false, ts=..., code=...` anchors from the right.
    if "ok" not in {p[2] for p in positions}:
        trailer_re = re.compile(r",\s*(ok=(?:true|false).*)$", re.DOTALL)
        tm = trailer_re.search(body)
        if tm:
            left = body[: tm.start()]
            right = tm.group(1)
            fields: dict[str, str] = {}
            head_match = _KEY_RE.match(left)
            if head_match and head_match.group(1) == "format":
                comma_p = left.find(", payload=")
                if comma_p != -1:
                    fields["format"] = left[head_match.end() : comma_p]
                    fields["payload"] = left[comma_p + len(", payload=") :]
            for kv in right.split(","):
                if "=" in kv:
                    k, v = kv.split("=", 1)
                    k = k.strip()
                    if k in _TOP_KEYS:
                        fields[k] = v.strip()
            return fields

    result: dict[str, str] = {}
    for idx, (_sep_pos, val_start, key) in enumerate(positions):
        val_end = positions[idx + 1][0] if idx + 1 < len(positions) else n
        result[key] = body[val_start:val_end]
    return result
