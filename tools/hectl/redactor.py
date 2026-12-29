# SPDX-License-Identifier: GPL-3.0-or-later
"""Best-effort redaction helper mirroring HyperEnhanced LogRedactor rules."""

from __future__ import annotations

import re
from typing import Any

_BEARER_RE = re.compile(r"(?i)(authorization\s*[:=]\s*bearer\s+)[A-Za-z0-9._~+/=-]+")
_KV_SECRET_RE = re.compile(
    r"(?i)((?:access_?token|refresh_?token|auth_?token|token|access_?key|api_?key|cookie|"
    r"set-cookie|session(?:_?id)?|service_?token|pass_?token|secret|password)\s*[:=]\s*)"
    r"([\"']?)([^\"'\s&,;}]+)(\2)"
)
_QUERY_SECRET_RE = re.compile(
    r"(?i)([?&](?:token|access_?token|access_?key|key|sign|sig|auth|session|ticket|code|cookie|pass)=)"
    r"([^&#\s\"']+)"
)
_ICS_URL_QUERY_RE = re.compile(r"(?i)(https?://[^\s\"']+\.ics)\?([^\s\"']+)")
_USER_PATH_RE = re.compile(r"(/data/user(?:_de)?/)\d+(/[^\s\"']*)")
_WIN_USER_PATH_RE = re.compile(r"([A-Za-z]:\\Users\\)[^\\\s\"']+")
_EMAIL_RE = re.compile(r"[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}")


def redact_text(text: str, max_chars: int = 0) -> str:
    if not text:
        return text
    out = _BEARER_RE.sub(r"\1<REDACTED>", text)
    out = _KV_SECRET_RE.sub(r"\1\2<REDACTED>\4", out)
    out = _QUERY_SECRET_RE.sub(r"\1<REDACTED>", out)
    out = _ICS_URL_QUERY_RE.sub(r"\1?<REDACTED>", out)
    out = _USER_PATH_RE.sub(r"\1<uid>\2", out)
    out = _WIN_USER_PATH_RE.sub(r"\1<user>", out)
    out = _EMAIL_RE.sub("<email>", out)
    if max_chars > 0 and len(out) > max_chars:
        out = out[:max_chars] + "...<truncated>"
    return out


def redact_value(value: Any) -> Any:
    if isinstance(value, str):
        return redact_text(value)
    if isinstance(value, list):
        return [redact_value(v) for v in value]
    if isinstance(value, dict):
        return {k: redact_value(v) for k, v in value.items()}
    return value
