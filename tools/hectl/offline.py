# SPDX-License-Identifier: GPL-3.0-or-later
"""Offline direct-read / emergency plane for PC-first hectl (zero main-app dependency)."""

from __future__ import annotations

import json
import re
from typing import Any, Callable, Dict, List, Optional, Sequence, Tuple

from . import EXIT_BAD_ARGS, EXIT_DENIED, EXIT_DRIFT, EXIT_ERROR, EXIT_OK
from .adb import AdbClient, HectlError, quote_posix
from .constants import (
    ALLOWED_LOGCAT_LEVELS,
    ALLOWED_LOGCAT_TAG_SET,
    CONFIG_SYNC_HOSTS,
    DE_CONFIG_HOSTS,
    HEALTH_PROBES,
    HOST_DISPLAY_NAMES,
    LSPOSED_LOG_DIR,
    PACKAGE_NAME_RE,
    PROTECTED_PACKAGES,
    SELF_PACKAGE,
    STANDALONE_CONFLICT_PACKAGES,
    SYSTEM_HOOK_CONFIG_PATH,
    ZYGISK_DISABLE_PATH,
    ZYGISK_STATUS_PATH,
)
from .redactor import redact_text, redact_value


def validate_logcat_request(tags: Sequence[str], level: str, lines: int) -> Tuple[List[str], str, int]:
    cleaned_tags = [t.strip() for t in tags if t.strip()]
    if not cleaned_tags:
        raise HectlError(EXIT_BAD_ARGS, "必须指定至少一个白名单 Tag（--tag XiaoAi,CoolApk）")
    disallowed = [t for t in cleaned_tags if t not in ALLOWED_LOGCAT_TAG_SET]
    if disallowed:
        raise HectlError(
            EXIT_DENIED,
            f"拒绝非白名单或非法 logcat Tag：{', '.join(disallowed)}",
        )
    norm_level = level.strip().upper()
    if norm_level not in ALLOWED_LOGCAT_LEVELS:
        raise HectlError(EXIT_BAD_ARGS, f"非法日志级别：{level}（可选 V/D/I/W/E/F/S）")
    clamped = max(1, min(500, lines))
    return sorted(set(cleaned_tags)), norm_level, clamped


def _read_status_files_script(target: Optional[str] = None) -> str:
    lines = [
        "emit_kv() {",
        '  k="$1"; p="$2"',
        '  if [ -r "$p" ]; then',
        '    printf "KV:%s=%s\\n" "$k" "$(cat "$p" 2>/dev/null | tr -d "\\r\\n")"',
        "  fi",
        "}",
    ]
    for probe in HEALTH_PROBES:
        if target and target not in (probe.package_name, probe.unit_id, probe.health_key):
            continue
        qk = quote_posix(probe.health_key)
        if probe.de_path:
            qd = quote_posix(probe.de_path)
            qc = quote_posix(probe.ce_path)
            lines.append(f"if [ -r {qd} ]; then emit_kv {qk} {qd}; else emit_kv {qk} {qc}; fi")
        else:
            lines.append(f"emit_kv {qk} {quote_posix(probe.ce_path)}")
    lines.append(f"emit_kv 'zygisk:status' {quote_posix(ZYGISK_STATUS_PATH)}")
    lines.append(
        f"if [ -f {quote_posix(ZYGISK_DISABLE_PATH)} ]; then echo 'KV:zygisk:disabled=true'; "
        f"else echo 'KV:zygisk:disabled=false'; fi"
    )
    return "\n".join(lines)


def _resolve_unit_state(obj: Dict[str, Any]) -> str:
    explicit = str(obj.get("state", "")).strip().upper()
    if explicit in {"OK", "PARTIAL", "FAILED", "UNKNOWN"}:
        return explicit
    ok_val = obj.get("ok")
    partial_val = bool(obj.get("partial", False))
    if ok_val is False:
        return "FAILED"
    if partial_val:
        return "PARTIAL"
    if ok_val is True:
        return "OK"
    return "UNKNOWN"


def offline_health(adb: AdbClient, target: Optional[str] = None) -> Dict[str, Any]:
    res = adb.su(_read_status_files_script(target), timeout=20.0)
    if res.returncode != 0 and not res.stdout.strip():
        raise HectlError(EXIT_ERROR, res.stderr.strip() or "离线读取状态文件失败（需要 Root）")

    raw_map: Dict[str, str] = {}
    for line in res.stdout.splitlines():
        if line.startswith("KV:") and "=" in line:
            k, v = line[3:].split("=", 1)
            raw_map[k] = v

    zygisk_disabled = raw_map.get("zygisk:disabled", "false") == "true"
    zygisk_raw = raw_map.get("zygisk:status", "")
    zygisk_info: Dict[str, Any] = {
        "state": "NOT_INSTALLED",
        "moduleVersion": "",
        "apiVersion": 0,
        "active": False,
        "disabled": zygisk_disabled,
        "error": None,
    }
    if zygisk_raw:
        try:
            zobj = json.loads(zygisk_raw)
            zygisk_info = {
                "state": zobj.get("state", "UNKNOWN"),
                "moduleVersion": zobj.get("moduleVersion", ""),
                "apiVersion": zobj.get("apiVersion", 0),
                "active": bool(zobj.get("active", False)),
                "disabled": bool(zobj.get("disabled", False)) or zygisk_disabled,
                "loadedTargets": zobj.get("loadedTargets", []),
                "runtimes": zobj.get("runtimes", []),
                "ts": zobj.get("ts", 0),
                "error": redact_text(str(zobj["error"])) if zobj.get("error") else None,
            }
        except json.JSONDecodeError:
            zygisk_info["state"] = "UNPARSEABLE"

    grouped: Dict[str, List[Dict[str, Any]]] = {}
    for probe in HEALTH_PROBES:
        if target and target not in (probe.package_name, probe.unit_id, probe.health_key):
            continue
        payload_raw = raw_map.get(probe.health_key, "")
        unit: Dict[str, Any] = {
            "unitId": probe.unit_id,
            "healthKey": probe.health_key,
            "state": "UNKNOWN",
            "ts": 0,
            "initCostMs": None,
            "slowCalls": None,
            "circuitBroken": None,
            "error": None,
        }
        if payload_raw:
            try:
                obj = json.loads(payload_raw)
                unit["state"] = _resolve_unit_state(obj)
                unit["ts"] = int(obj.get("ts", 0) or 0)
                unit["initCostMs"] = obj.get("initCostMs")
                unit["slowCalls"] = obj.get("slowCalls")
                unit["circuitBroken"] = obj.get("circuitBroken")
                if unit["state"] in {"FAILED", "PARTIAL"} and obj.get("error"):
                    unit["error"] = redact_text(str(obj["error"]))
            except json.JSONDecodeError:
                unit["state"] = "UNKNOWN"
                unit["error"] = "status json unparseable"
        grouped.setdefault(probe.package_name, []).append(unit)

    hosts: List[Dict[str, Any]] = []
    for pkg, units in grouped.items():
        states = {u["state"] for u in units}
        if "FAILED" in states:
            host_state = "FAILED"
        elif "PARTIAL" in states:
            host_state = "PARTIAL"
        elif "OK" in states:
            host_state = "OK"
        else:
            host_state = "UNKNOWN"
        hosts.append({
            "packageName": pkg,
            "displayName": HOST_DISPLAY_NAMES.get(pkg, pkg),
            "state": host_state,
            "circuitBroken": any(u.get("circuitBroken") is True for u in units),
            "errors": [f"[{u['unitId']}] {u['error']}" for u in units if u.get("error")],
            "units": units,
        })

    return {
        "mode": "offline",
        "zygisk": zygisk_info,
        "hosts": hosts,
    }


def _build_config_diff_script() -> str:
    lines = [
        "stat_cfg() {",
        '  label="$1"; p="$2"; dir_check="$3"',
        '  if [ -n "$dir_check" ] && [ ! -d "$dir_check" ]; then',
        '    printf "CFG:%s|NOT_INSTALLED|0|0|-\\n" "$label"',
        "    return",
        "  fi",
        '  if [ -f "$p" ]; then',
        '    sz="$(stat -c %s "$p" 2>/dev/null || echo 0)"',
        '    mt="$(stat -c %Y "$p" 2>/dev/null || echo 0)"',
        '    hs="$(sha256sum "$p" 2>/dev/null | cut -d" " -f1)"',
        '    printf "CFG:%s|OK|%s|%s|%s\\n" "$label" "$sz" "$mt" "${hs:-err}"',
        "  else",
        '    printf "CFG:%s|MISSING|0|0|-\\n" "$label"',
        "  fi",
        "}",
        f"stat_cfg 'system' {quote_posix(SYSTEM_HOOK_CONFIG_PATH)} ''",
    ]
    for pkg in CONFIG_SYNC_HOSTS:
        ce_dir = f"/data/user/0/{pkg}"
        ce_path = f"{ce_dir}/files/hyper_enhanced_hook_config.json"
        lines.append(f"stat_cfg {quote_posix(pkg + ':ce')} {quote_posix(ce_path)} {quote_posix(ce_dir)}")
        if pkg in DE_CONFIG_HOSTS:
            de_dir = f"/data/user_de/0/{pkg}"
            de_path = f"{de_dir}/files/hyper_enhanced_hook_config.json"
            lines.append(f"stat_cfg {quote_posix(pkg + ':de')} {quote_posix(de_path)} {quote_posix(de_dir)}")
    return "\n".join(lines)


def offline_config_diff(adb: AdbClient) -> Dict[str, Any]:
    res = adb.su(_build_config_diff_script(), timeout=20.0)
    if res.returncode != 0 and not res.stdout.strip():
        raise HectlError(EXIT_ERROR, res.stderr.strip() or "离线读取配置文件摘要失败（需要 Root）")

    baseline: Optional[Dict[str, Any]] = None
    entries: List[Dict[str, Any]] = []
    drift = False

    for line in res.stdout.splitlines():
        if not line.startswith("CFG:"):
            continue
        parts = line[4:].split("|")
        if len(parts) != 5:
            continue
        label, status, size_s, mtime_s, sha256 = parts
        entry = {
            "target": label,
            "status": status,
            "sizeBytes": int(size_s) if size_s.isdigit() else 0,
            "mtimeEpoch": int(mtime_s) if mtime_s.isdigit() else 0,
            "sha256": "" if sha256 == "-" else sha256,
            "matchesBaseline": False,
        }
        if label == "system":
            baseline = entry
            entry["matchesBaseline"] = status == "OK"
            if status != "OK":
                drift = True
        else:
            entries.append(entry)

    base_hash = baseline["sha256"] if baseline and baseline["status"] == "OK" else ""
    for entry in entries:
        if entry["status"] == "NOT_INSTALLED":
            entry["matchesBaseline"] = True
            continue
        if entry["status"] != "OK":
            drift = True
            entry["matchesBaseline"] = False
            continue
        same = bool(base_hash) and entry["sha256"] == base_hash
        entry["matchesBaseline"] = same
        if not same:
            drift = True

    return {
        "mode": "offline",
        "baseline": baseline,
        "drift": drift,
        "entries": entries,
        "hint": (
            "检测到宿主配置缺失或与 system 基准不一致，请执行 hectl config sync"
            if drift
            else "所有已安装宿主 CE/DE 配置与 system 基准完全一致"
        ),
    }


def offline_log_host(
    adb: AdbClient,
    tags: Sequence[str],
    level: str,
    lines: int,
    follow: bool,
    on_line: Callable[[str], None],
) -> Dict[str, Any]:
    safe_tags, safe_level, safe_lines = validate_logcat_request(tags, level, lines)
    captured: List[str] = []

    def _handle(line: str) -> None:
        safe = redact_text(line, max_chars=1024)
        if follow:
            on_line(safe)
        else:
            captured.append(safe)

    adb.stream_logcat(safe_tags, safe_level, safe_lines, follow=follow, on_line=_handle)
    return {
        "mode": "offline",
        "tags": safe_tags,
        "level": safe_level,
        "count": len(captured),
        "lines": captured,
    }


def offline_lsposed_log(adb: AdbClient, lines: int = 80) -> Dict[str, Any]:
    clamped = max(1, min(500, lines))
    script = (
        f"f=$(ls -t {quote_posix(LSPOSED_LOG_DIR)}/modules_*.log 2>/dev/null | head -n 1); "
        f'if [ -z "$f" ]; then echo "NO_LOG"; exit 0; fi; '
        f'echo "FILE:$f"; tail -n {clamped} "$f"'
    )
    res = adb.su(script, timeout=15.0)
    if res.returncode != 0:
        raise HectlError(EXIT_ERROR, res.stderr.strip() or "读取 LSPosed 日志失败（需要 Root）")
    raw_lines = res.stdout.splitlines()
    if not raw_lines or raw_lines[0] == "NO_LOG":
        return {"mode": "offline", "file": "", "count": 0, "lines": []}
    file_path = raw_lines[0][5:] if raw_lines[0].startswith("FILE:") else ""
    body = [redact_text(ln, max_chars=1024) for ln in raw_lines[1:]]
    return {"mode": "offline", "file": file_path, "count": len(body), "lines": body}


def offline_zygisk(adb: AdbClient, action: str) -> Dict[str, Any]:
    if action == "status":
        h = offline_health(adb, target="__zygisk_only__")
        return h["zygisk"]
    if action == "disable":
        script = (
            f"mkdir -p {quote_posix(SYSTEM_HOOK_CONFIG_PATH.rsplit('/', 1)[0])} && "
            f"touch {quote_posix(ZYGISK_DISABLE_PATH)} && "
            f"chmod 644 {quote_posix(ZYGISK_DISABLE_PATH)}"
        )
        res = adb.su(script, timeout=15.0)
        if res.returncode != 0:
            raise HectlError(EXIT_ERROR, res.stderr.strip() or "写入 zygisk_disable 熔断标记失败")
        return {"ok": True, "action": "disable", "disabled": True, "path": ZYGISK_DISABLE_PATH}
    if action == "enable":
        res = adb.su(f"rm -f {quote_posix(ZYGISK_DISABLE_PATH)}", timeout=15.0)
        if res.returncode != 0:
            raise HectlError(EXIT_ERROR, res.stderr.strip() or "移除 zygisk_disable 熔断标记失败")
        return {"ok": True, "action": "enable", "disabled": False, "path": ZYGISK_DISABLE_PATH}
    raise HectlError(EXIT_BAD_ARGS, f"未知 zygisk 操作：{action}")


def offline_host_restart(adb: AdbClient, target: str) -> Dict[str, Any]:
    if target in PROTECTED_PACKAGES:
        raise HectlError(EXIT_DENIED, f"拒绝强停受保护或未授权宿主：{target}")
    if target == "regular":
        targets = [p for p in CONFIG_SYNC_HOSTS if p not in PROTECTED_PACKAGES]
    else:
        if not PACKAGE_NAME_RE.match(target):
            raise HectlError(EXIT_BAD_ARGS, f"非法包名：{target}")
        targets = [target]
    for pkg in targets:
        adb.su(f"am force-stop {quote_posix(pkg)}", timeout=15.0)
    return {"mode": "offline", "ok": True, "restarted": targets}


def probe_device_summary(adb: AdbClient) -> Dict[str, Any]:
    serial = adb.resolve_serial()
    conflict_list = " ".join(quote_posix(p) for p in STANDALONE_CONFLICT_PACKAGES)
    script = (
        "echo MODEL=$(getprop ro.product.model);"
        "echo DEVICE=$(getprop ro.product.device);"
        "echo HYPEROS=$(getprop ro.mi.os.version.name);"
        "echo ANDROID=$(getprop ro.build.version.release);"
        "echo SDK=$(getprop ro.build.version.sdk);"
        f"echo SELF_VER=$(dumpsys package {SELF_PACKAGE} | grep -m1 'versionName=' | sed 's/.*versionName=//' | tr -d '\\r');"
        f"echo SELF_CODE=$(dumpsys package {SELF_PACKAGE} | grep -m1 'versionCode=' | sed 's/.*versionCode=//; s/ .*//' | tr -d '\\r');"
        f"echo HAS_PROVIDER=$(dumpsys package {SELF_PACKAGE} | grep -q 'DebugCommandProvider' && echo true || echo false);"
        f"for p in {conflict_list}; do pm path \"$p\" >/dev/null 2>&1 && echo CONFLICT=$p; done; true"
    )
    res = adb.shell(script, timeout=20.0)
    kv: Dict[str, str] = {}
    conflicts: List[str] = []
    for line in res.stdout.splitlines():
        if line.startswith("CONFLICT="):
            conflicts.append(line[9:].strip())
        elif "=" in line:
            k, v = line.split("=", 1)
            kv[k.strip()] = v.strip()
    return {
        "serial": serial,
        "model": kv.get("MODEL", ""),
        "device": kv.get("DEVICE", ""),
        "hyperOsVersion": kv.get("HYPEROS", ""),
        "androidVersion": kv.get("ANDROID", ""),
        "sdkInt": int(kv["SDK"]) if kv.get("SDK", "").isdigit() else 0,
        "appVersionName": kv.get("SELF_VER", ""),
        "appVersionCode": int(kv["SELF_CODE"]) if kv.get("SELF_CODE", "").isdigit() else 0,
        "debugProviderRegistered": kv.get("HAS_PROVIDER", "false") == "true",
        "conflictPackages": conflicts,
    }


def extract_version_label(raw: str) -> str:
    m = re.search(r"versionName=([^\s]+)", raw)
    return m.group(1) if m else ""


def redact_dict(data: Any) -> Any:
    return redact_value(data)


def exit_code_for_drift(has_drift: bool) -> int:
    return EXIT_DRIFT if has_drift else EXIT_OK
