# SPDX-License-Identifier: GPL-3.0-or-later
"""Command tree, safety checks, formatting, and agent composite workflows for hectl."""

from __future__ import annotations

import json
import os
import subprocess
import sys
import time
from dataclasses import dataclass
from typing import Any, Callable, Dict, List, Optional, Sequence, Tuple

from . import (
    EXIT_BAD_ARGS,
    EXIT_DENIED,
    EXIT_DRIFT,
    EXIT_ERROR,
    EXIT_OK,
    EXIT_UNAVAILABLE,
    VERSION,
)
from .adb import AdbClient, HectlError, quote_posix
from .constants import (
    ALLOWED_HOST_VERBOSE,
    ALLOWED_LOGCAT_TAGS,
    CHANNEL_APK_MAP,
    CORE_SMOKE_HOSTS,
    DATE_ISO_RE,
    FORBIDDEN_COMMANDS,
    NEW_SMOKE_HOSTS,
    PACKAGE_NAME_RE,
    PROTECTED_PACKAGES,
    SMOKE_CACHE_PATHS,
    UNIT_ID_RE,
)
from .offline import (
    offline_config_diff,
    offline_health,
    offline_host_restart,
    offline_log_host,
    offline_lsposed_log,
    offline_zygisk,
    probe_device_summary,
    validate_logcat_request,
)
from .redactor import redact_text, redact_value


HELP_TEXT = """hectl - HyperEnhanced PC-first CLI (for developers & LLM coding agents)

用法:
  hectl <command> [subcommand] [args] [global options]

全局选项 (可置于命令前或后):
  --json                 输出严格可解析的纯净 JSON
  --offline              跳过主 App IPC，使用受控离线直读平面 (需 Root)
  -s, --serial <id>      指定 ADB 设备序列号 (默认 ANDROID_SERIAL / 单设备)
  --no-color             禁用终端着色
  -V, --version          显示版本信息
  -h, --help             显示帮助

基础命令:
  ping / version                         探测在线 DebugCommandProvider 状态与渠道
  health [target] [--strict]             查看环境、宿主/单元健康与性能指标
  switch list | get <key> | set <k> <v>  读取或修改功能开关 (自动同步宿主)
  config dump | diff | sync [target]     配置快照审查、CE/DE 差异比对与强制同步
  config export [-o <path>]              导出配置快照 JSON
  config import <path|json>              从文件或 JSON 字符串导入布尔开关
  log main [--level L] [--tag T] [-n N]  筛选主进程环形日志 (--keyword K)
  log host --tag T1,T2 [-n N] [--follow] 读取/流式跟踪白名单宿主 logcat
  log lsposed [-n N]                     只读查看最新 LSPosed 模块日志
  log level <0..3> [--host-verbose M]    设置主进程日志级别与宿主详细日志 (off|30m|2h)
  log clear [--reason TEXT]              清空主进程日志并自动留存审计首条记录
  audit [--denied-only] [-n N]           查看 RootGateway 审计日志
  host list | restart <pkg|regular>      查看宿主或按白名单安全重启 (禁强停系统核心)
  dexkit status [target] | clear <t>     查看/清理按版本分桶的 DexKit 缓存
  circuit list | reset <unitId>          查看/重置非阻塞熔断器状态
  zygisk status | enable | disable       查看 Zygisk 状态或切换离线应急熔断
  diag bundle [--format json|md] [-o P]  导出统一脱敏诊断包
  xiaoai trace                           查看小爱点歌路由命中轨迹
  reminder dry-run [--date YYYY-MM-DD]   课表闹钟与倒计时只读预演
  ui open <route> [--tag T]              生成/触发界面跳转指令
  ui scenario <name>                     切换模板调试场景 (:app-ui)

开发者 / Coding Agent 复合命令:
  doctor                                 一键全量体检 (设备+APK+健康+CE/DE一致性+Zygisk)
  smoke <pkg|new|core> [--wait N]        受控冷启宿主冒烟 (存活PID+状态JSON+缓存+回桌面)
  deploy [--channel private|debug|public] [--skip-build] [--no-sync]
                                         一键装包并带冷启动重试执行 config.sync

退出码:
  0=成功  1=执行失败  2=参数错误  3=安全策略拒绝(-403)  4=设备/IPC不可用  5=漂移/熔断/PARTIAL/崩溃
"""


@dataclass
class GlobalOptions:
    json_mode: bool = False
    offline: bool = False
    serial: Optional[str] = None
    no_color: bool = False
    help_flag: bool = False
    version_flag: bool = False


def extract_global_options(argv: Sequence[str]) -> Tuple[GlobalOptions, List[str]]:
    opts = GlobalOptions()
    rest: List[str] = []
    i = 0
    while i < len(argv):
        tok = argv[i]
        if tok == "--json":
            opts.json_mode = True
        elif tok == "--offline":
            opts.offline = True
        elif tok == "--no-color":
            opts.no_color = True
        elif tok in ("-h", "--help"):
            opts.help_flag = True
        elif tok in ("-V", "--version"):
            opts.version_flag = True
        elif tok in ("-s", "--serial"):
            if i + 1 >= len(argv):
                raise HectlError(EXIT_BAD_ARGS, f"选项 {tok} 缺少设备序列号参数")
            opts.serial = argv[i + 1]
            i += 1
        elif tok.startswith("--serial="):
            opts.serial = tok.split("=", 1)[1]
        else:
            rest.append(tok)
        i += 1
    return opts, rest


def _parse_flag(args: Sequence[str], names: Tuple[str, ...], default: Optional[str] = None) -> Tuple[Optional[str], List[str]]:
    out: List[str] = []
    val = default
    i = 0
    while i < len(args):
        tok = args[i]
        matched = False
        for nm in names:
            if tok == nm:
                if i + 1 >= len(args):
                    raise HectlError(EXIT_BAD_ARGS, f"选项 {nm} 缺少参数值")
                val = args[i + 1]
                i += 1
                matched = True
                break
            if tok.startswith(nm + "="):
                val = tok.split("=", 1)[1]
                matched = True
                break
        if not matched:
            out.append(tok)
        i += 1
    return val, out


def _pop_bool_flag(args: Sequence[str], name: str) -> Tuple[bool, List[str]]:
    found = False
    out: List[str] = []
    for tok in args:
        if tok == name:
            found = True
        else:
            out.append(tok)
    return found, out


def _parse_int_opt(raw: Optional[str], name: str, default: int, lo: int, hi: int) -> int:
    if raw is None:
        return default
    try:
        v = int(raw)
    except ValueError as exc:
        raise HectlError(EXIT_BAD_ARGS, f"选项 {name} 必须为整数：{raw}") from exc
    if v < lo or v > hi:
        raise HectlError(EXIT_BAD_ARGS, f"选项 {name} 越界：{v}（允许 {lo}..{hi}）")
    return v


def _repo_root() -> str:
    return os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))


def _format_human(data: Any) -> str:
    if isinstance(data, str):
        return data
    if isinstance(data, dict):
        if "hosts" in data and "zygisk" in data and isinstance(data["hosts"], list):
            lines = []
            z = data.get("zygisk") or {}
            lines.append(
                f"Zygisk: {z.get('state', 'UNKNOWN')} "
                f"(ver={z.get('moduleVersion') or '-'}, api={z.get('apiVersion', 0)}, disabled={z.get('disabled', False)})"
            )
            for h in data["hosts"]:
                st = h.get("state", "UNKNOWN")
                errs = h.get("errors") or []
                suffix = f" | {'; '.join(errs)}" if errs else ""
                lines.append(f"  [{st:<7}] {h.get('packageName', ''):<26} {h.get('displayName', '')}{suffix}")
            return "\n".join(lines)
        if "baseline" in data and "entries" in data:
            base = data.get("baseline") or {}
            lines = [
                f"baseline(system): {base.get('status')} size={base.get('sizeBytes')} sha={str(base.get('sha256', ''))[:12]}",
            ]
            for e in data["entries"]:
                if e.get("status") == "NOT_INSTALLED":
                    continue
                mark = "OK" if e.get("matchesBaseline") else "DRIFT"
                lines.append(
                    f"  [{mark:<5}] {e['target']:<32} status={e['status']} size={e['sizeBytes']} sha={e['sha256'][:12]}"
                )
            lines.append(data.get("hint", ""))
            return "\n".join(lines)
        if "device" in data and "issues" in data:
            dev = data["device"]
            lines = [
                f"Device: {dev.get('model')} ({dev.get('device')}) HyperOS {dev.get('hyperOsVersion')} / Android {dev.get('androidVersion')} (API {dev.get('sdkInt')})",
                f"App:    {dev.get('appVersionName')} ({dev.get('appVersionCode')}) provider={dev.get('debugProviderRegistered')}",
                f"Status: {'OK' if data.get('ok') else 'ISSUES FOUND (' + str(len(data.get('issues', []))) + ')'}",
            ]
            for iss in data.get("issues", []):
                lines.append(f"  - [{iss.get('severity')}] {iss.get('area')}: {iss.get('message')}")
            return "\n".join(lines)
        if "results" in data and isinstance(data["results"], list):
            lines = []
            for r in data["results"]:
                lines.append(
                    f"  [{'OK' if r.get('ok') else 'FAIL'}] {r.get('packageName')}: "
                    f"pid={r.get('pid') or '-'} state={r.get('state')} init={r.get('initCostMs')}ms "
                    f"cache={r.get('cachePresent')} {r.get('error') or ''}".rstrip()
                )
            return "\n".join(lines)
        if "lines" in data and isinstance(data["lines"], list):
            return "\n".join(str(x) for x in data["lines"])
        if "entries" in data and isinstance(data["entries"], list):
            lines = [f"count={data.get('count', len(data['entries']))}"]
            for e in data["entries"]:
                if isinstance(e, dict) and "actionName" in e:
                    lines.append(
                        f"  {e.get('timestampMs')} {e.get('callerId')} {e.get('actionName')} "
                        f"ok={e.get('success')} code={e.get('exitCode')} dur={e.get('durationMs')}ms"
                    )
                elif isinstance(e, dict) and "tag" in e:
                    lines.append(f"  {e.get('timestampMs')} {e.get('level')}/{e.get('tag')}: {e.get('message')}")
                else:
                    lines.append("  " + json.dumps(e, ensure_ascii=False))
            return "\n".join(lines)
    return json.dumps(data, ensure_ascii=False, indent=2)


def _emit_ok(data: Any, opts: GlobalOptions, stdout: Any, raw_text: bool = False) -> int:
    safe_data = redact_value(data)
    if opts.json_mode:
        stdout.write(json.dumps({"ok": True, "code": EXIT_OK, "data": safe_data}, ensure_ascii=False) + "\n")
    elif raw_text and isinstance(safe_data, str):
        stdout.write(safe_data if safe_data.endswith("\n") else safe_data + "\n")
    else:
        stdout.write(_format_human(safe_data) + "\n")
    return EXIT_OK


def _emit_result(data: Any, code: int, opts: GlobalOptions, stdout: Any) -> int:
    safe_data = redact_value(data)
    if opts.json_mode:
        stdout.write(json.dumps({"ok": code == EXIT_OK, "code": code, "data": safe_data}, ensure_ascii=False) + "\n")
    else:
        stdout.write(_format_human(safe_data) + "\n")
    return code


def _emit_error(code: int, message: str, opts: GlobalOptions, stdout: Any, stderr: Any) -> int:
    safe_msg = redact_text(message)
    if opts.json_mode:
        stdout.write(json.dumps({"ok": False, "code": code, "error": safe_msg}, ensure_ascii=False) + "\n")
    else:
        stderr.write(f"error[{code}]: {safe_msg}\n")
    return code


def _call_online(
    adb: AdbClient,
    method: str,
    arg: Optional[str] = None,
    extras: Optional[Dict[str, str]] = None,
) -> Tuple[int, Any, str, str]:
    res = adb.content_call(method, arg=arg, extras=extras)
    return res.code, res.data, res.error, res.format


def _run_doctor(adb: AdbClient, opts: GlobalOptions) -> Tuple[int, Dict[str, Any]]:
    device = probe_device_summary(adb)
    issues: List[Dict[str, str]] = []

    if not device["appVersionName"]:
        issues.append({"severity": "ERROR", "area": "app", "message": "未检测到 com.hyper.enhanced"})
    if device["conflictPackages"]:
        issues.append({
            "severity": "WARN",
            "area": "conflicts",
            "message": f"检测到独立冲突模块：{', '.join(device['conflictPackages'])}",
        })

    health_data: Optional[Dict[str, Any]] = None
    health_source = "offline"
    if not opts.offline and device["debugProviderRegistered"]:
        code, data, err, _ = _call_online(adb, "health")
        if code == EXIT_OK and isinstance(data, dict):
            health_data = data
            health_source = "online"
        else:
            issues.append({"severity": "WARN", "area": "ipc", "message": f"在线 IPC 不可用，已自动回退离线：{err}"})

    if health_data is None:
        health_data = offline_health(adb)

    for host in health_data.get("hosts", []):
        st = host.get("state")
        pkg = host.get("packageName")
        if st == "FAILED":
            issues.append({"severity": "ERROR", "area": f"host:{pkg}", "message": "; ".join(host.get("errors") or ["FAILED"])})
        elif host.get("circuitBroken"):
            issues.append({"severity": "ERROR", "area": f"circuit:{pkg}", "message": "存在熔断单元"})
        elif st == "PARTIAL":
            issues.append({"severity": "WARN", "area": f"host:{pkg}", "message": "; ".join(host.get("errors") or ["PARTIAL"])})

    missing_scopes = health_data.get("missingScopes") or []
    if missing_scopes:
        issues.append({"severity": "ERROR", "area": "lsposed", "message": f"缺少作用域：{', '.join(missing_scopes)}"})

    cfg_diff = offline_config_diff(adb)
    if cfg_diff.get("drift"):
        bad_targets = [
            e["target"] for e in cfg_diff.get("entries", []) if not e.get("matchesBaseline")
        ]
        issues.append({
            "severity": "ERROR",
            "area": "config_diff",
            "message": f"CE/DE 配置漂移或缺失：{', '.join(bad_targets) or 'system'}",
        })

    has_error = any(i["severity"] == "ERROR" for i in issues)
    report = {
        "ok": not has_error,
        "healthSource": health_source,
        "device": device,
        "configDiff": cfg_diff,
        "health": health_data,
        "issues": issues,
    }
    return (EXIT_DRIFT if has_error else EXIT_OK), report


def _run_smoke(
    adb: AdbClient,
    target: str,
    wait_seconds: float,
    sleeper: Callable[[float], None] = time.sleep,
) -> Tuple[int, Dict[str, Any]]:
    if target == "new":
        packages = list(NEW_SMOKE_HOSTS)
    elif target == "core":
        packages = list(CORE_SMOKE_HOSTS)
    else:
        if target in PROTECTED_PACKAGES:
            raise HectlError(EXIT_DENIED, f"拒绝冒烟重启受保护包：{target}")
        if not PACKAGE_NAME_RE.match(target):
            raise HectlError(EXIT_BAD_ARGS, f"无效冒烟目标：{target}（可选包名 / new / core）")
        packages = [target]

    results: List[Dict[str, Any]] = []
    has_failure = False

    for pkg in packages:
        adb.su(f"am force-stop {quote_posix(pkg)}", timeout=15.0)
        adb.shell(f"monkey -p {quote_posix(pkg)} -c android.intent.category.LAUNCHER 1", timeout=20.0)
        if wait_seconds > 0:
            sleeper(wait_seconds)
        pid_res = adb.shell(f"pidof {quote_posix(pkg)}", timeout=10.0)
        pid = pid_res.stdout.strip().split()[0] if pid_res.stdout.strip() else ""

        h = offline_health(adb, target=pkg)
        host_entry = h["hosts"][0] if h["hosts"] else {"state": "UNKNOWN", "circuitBroken": False, "units": [], "errors": []}
        units = host_entry.get("units") or []
        init_cost = next((u.get("initCostMs") for u in units if u.get("initCostMs") is not None), None)
        state = host_entry.get("state", "UNKNOWN")
        circuit = bool(host_entry.get("circuitBroken", False))

        cache_present: Dict[str, bool] = {}
        for cp in SMOKE_CACHE_PATHS.get(pkg, ()):
            ck = adb.su(f"[ -f {quote_posix(cp)} ] && echo 1 || echo 0", timeout=10.0)
            cache_present[os.path.basename(cp)] = ck.stdout.strip() == "1"

        ok = bool(pid) and state != "FAILED" and not circuit
        if not ok:
            has_failure = True
        results.append({
            "packageName": pkg,
            "ok": ok,
            "pid": pid or None,
            "state": state,
            "circuitBroken": circuit,
            "initCostMs": init_cost,
            "errors": host_entry.get("errors") or [],
            "cachePresent": cache_present,
        })

    adb.shell("input keyevent KEYCODE_HOME", timeout=10.0)
    return (EXIT_DRIFT if has_failure else EXIT_OK), {
        "target": target,
        "waitSeconds": wait_seconds,
        "ok": not has_failure,
        "results": results,
    }


def _run_deploy(
    adb: AdbClient,
    channel: str,
    skip_build: bool,
    no_sync: bool,
    sleeper: Callable[[float], None] = time.sleep,
) -> Tuple[int, Dict[str, Any]]:
    if channel not in CHANNEL_APK_MAP:
        raise HectlError(EXIT_BAD_ARGS, f"非法渠道：{channel}（可选 private / debug / public）")
    apk_name, gradle_task = CHANNEL_APK_MAP[channel]
    repo = _repo_root()
    apk_path = os.path.join(repo, "APKS", apk_name)

    if not skip_build:
        gradle_bin = os.path.join(repo, "gradlew.bat" if os.name == "nt" else "gradlew")
        proc = subprocess.run([gradle_bin, gradle_task, "--no-daemon"], cwd=repo, check=False)
        if proc.returncode != 0:
            raise HectlError(EXIT_ERROR, f"构建失败：{gradle_task}（exit={proc.returncode}）")

    install_res = adb.install_apk(apk_path)
    if install_res.returncode != 0 or "Success" not in (install_res.stdout + install_res.stderr):
        raise HectlError(EXIT_ERROR, install_res.stderr.strip() or install_res.stdout.strip() or "adb install 失败")

    sync_attempts = 0
    sync_ok = False
    sync_error = ""
    if not no_sync and channel != "public":
        for attempt in range(1, 4):
            sync_attempts = attempt
            code, _, err, _ = _call_online(adb, "config.sync")
            if code == EXIT_OK:
                sync_ok = True
                sync_error = ""
                break
            sync_error = err
            # Gracefully handle cold-start lateinit race inside DebugCommandProvider
            if "prefsDataSource" in err or code == EXIT_UNAVAILABLE:
                if attempt < 3:
                    sleeper(1.5)
                    continue
            break

    return EXIT_OK, {
        "ok": True,
        "channel": channel,
        "apkPath": apk_path,
        "built": not skip_build,
        "installed": True,
        "syncSkipped": no_sync or channel == "public",
        "syncOk": sync_ok,
        "syncAttempts": sync_attempts,
        "syncError": sync_error or None,
    }


def dispatch(
    argv: Sequence[str],
    adb: Optional[AdbClient] = None,
    stdout: Any = None,
    stderr: Any = None,
    sleeper: Callable[[float], None] = time.sleep,
) -> int:
    out = stdout if stdout is not None else sys.stdout
    err = stderr if stderr is not None else sys.stderr

    try:
        opts, args = extract_global_options(argv)
    except HectlError as exc:
        return _emit_error(exc.code, exc.message, GlobalOptions(), out, err)

    if opts.version_flag:
        return _emit_ok({"name": "hectl", "version": VERSION, "mode": "pc-first"}, opts, out)
    if opts.help_flag or not args:
        if opts.json_mode and not opts.help_flag:
            return _emit_error(EXIT_BAD_ARGS, "缺少命令名称，请使用 --help 查看用法", opts, out, err)
        out.write(HELP_TEXT)
        return EXIT_OK

    client = adb if adb is not None else AdbClient(serial=opts.serial)
    cmd = args[0].strip().lower()
    sub_args = args[1:]

    if cmd in FORBIDDEN_COMMANDS:
        return _emit_error(
            EXIT_DENIED,
            "Policy denied (-403): arbitrary shell execution is strictly forbidden.",
            opts,
            out,
            err,
        )

    try:
        if cmd == "version":
            return _emit_ok({"name": "hectl", "version": VERSION, "mode": "pc-first"}, opts, out)

        if cmd == "ping":
            if opts.offline:
                return _emit_ok(probe_device_summary(client), opts, out)
            code, data, emsg, _ = _call_online(client, "ping")
            return _emit_ok(data, opts, out) if code == EXIT_OK else _emit_error(code, emsg, opts, out, err)

        if cmd in ("health", "status"):
            strict, rem = _pop_bool_flag(sub_args, "--strict")
            target = rem[0] if rem else None
            if opts.offline:
                data = offline_health(client, target=target)
            else:
                code, data, emsg, _ = _call_online(client, "health", arg=target)
                if code != EXIT_OK:
                    return _emit_error(code, emsg, opts, out, err)
            has_issue = False
            if isinstance(data, dict):
                has_issue = any(
                    h.get("state") in ("FAILED", "PARTIAL") or h.get("circuitBroken")
                    for h in data.get("hosts", [])
                )
            return _emit_result(data, EXIT_DRIFT if (strict and has_issue) else EXIT_OK, opts, out)

        if cmd == "switch":
            if not sub_args:
                raise HectlError(EXIT_BAD_ARGS, "用法：hectl switch <list|get|set>")
            act = sub_args[0].lower()
            if act == "list":
                code, data, emsg, _ = _call_online(client, "switch.list")
            elif act == "get":
                if len(sub_args) < 2:
                    raise HectlError(EXIT_BAD_ARGS, "用法：hectl switch get <key>")
                code, data, emsg, _ = _call_online(client, "switch.get", arg=sub_args[1])
            elif act == "set":
                if len(sub_args) < 3:
                    raise HectlError(EXIT_BAD_ARGS, "用法：hectl switch set <key> <true|false>")
                val = sub_args[2].strip().lower()
                if val not in ("true", "false"):
                    raise HectlError(EXIT_BAD_ARGS, f"开关值必须为 true 或 false：{sub_args[2]}")
                code, data, emsg, _ = _call_online(
                    client, "switch.set", extras={"key": sub_args[1], "value": val}
                )
            else:
                raise HectlError(EXIT_BAD_ARGS, f"未知 switch 子命令：{act}")
            return _emit_ok(data, opts, out) if code == EXIT_OK else _emit_error(code, emsg, opts, out, err)

        if cmd == "config":
            if not sub_args:
                raise HectlError(EXIT_BAD_ARGS, "用法：hectl config <dump|diff|sync|export|import>")
            act = sub_args[0].lower()
            if act == "dump":
                code, data, emsg, _ = _call_online(client, "config.dump")
                return _emit_ok(data, opts, out) if code == EXIT_OK else _emit_error(code, emsg, opts, out, err)
            if act == "diff":
                if opts.offline:
                    res = offline_config_diff(client)
                    return _emit_result(res, EXIT_DRIFT if res["drift"] else EXIT_OK, opts, out)
                code, data, emsg, _ = _call_online(client, "config.diff")
                return _emit_ok(data, opts, out) if code == EXIT_OK else _emit_error(code, emsg, opts, out, err)
            if act == "sync":
                target = sub_args[1] if len(sub_args) > 1 else None
                code, data, emsg, _ = _call_online(client, "config.sync", arg=target)
                return _emit_ok(data, opts, out) if code == EXIT_OK else _emit_error(code, emsg, opts, out, err)
            if act == "export":
                out_path, _ = _parse_flag(sub_args[1:], ("-o", "--output"))
                code, data, emsg, _ = _call_online(client, "config.export")
                if code != EXIT_OK:
                    return _emit_error(code, emsg, opts, out, err)
                if out_path:
                    with open(out_path, "w", encoding="utf-8") as fh:
                        json.dump(redact_value(data), fh, ensure_ascii=False, indent=2)
                    return _emit_ok({"ok": True, "exportedTo": out_path}, opts, out)
                return _emit_ok(data, opts, out)
            if act == "import":
                if len(sub_args) < 2:
                    raise HectlError(EXIT_BAD_ARGS, "用法：hectl config import <path|json>")
                src = sub_args[1]
                if os.path.isfile(src):
                    with open(src, "r", encoding="utf-8") as fh:
                        payload = fh.read()
                else:
                    payload = src
                code, data, emsg, _ = _call_online(client, "config.import", extras={"payload": payload})
                return _emit_ok(data, opts, out) if code == EXIT_OK else _emit_error(code, emsg, opts, out, err)
            raise HectlError(EXIT_BAD_ARGS, f"未知 config 子命令：{act}")

        if cmd == "log":
            if not sub_args:
                raise HectlError(EXIT_BAD_ARGS, "用法：hectl log <main|host|lsposed|level|clear>")
            act = sub_args[0].lower()
            rest = sub_args[1:]
            if act == "main":
                level, rest = _parse_flag(rest, ("--level", "-l"))
                tag, rest = _parse_flag(rest, ("--tag", "-t"))
                kw, rest = _parse_flag(rest, ("--keyword", "-k"))
                limit_s, _ = _parse_flag(rest, ("-n", "--lines"))
                limit = _parse_int_opt(limit_s, "--lines", 80, 1, 500)
                extras: Dict[str, str] = {"limit": str(limit)}
                if level:
                    extras["level"] = level
                if tag:
                    extras["tag"] = tag
                if kw:
                    extras["keyword"] = kw
                code, data, emsg, _ = _call_online(client, "log.main", extras=extras)
                return _emit_ok(data, opts, out) if code == EXIT_OK else _emit_error(code, emsg, opts, out, err)
            if act == "host":
                follow, rest = _pop_bool_flag(rest, "--follow")
                tag_s, rest = _parse_flag(rest, ("--tag", "--tags", "-t"), default="")
                level_s, rest = _parse_flag(rest, ("--level", "-l"), default="I")
                lines_s, _ = _parse_flag(rest, ("-n", "--lines"))
                lines = _parse_int_opt(lines_s, "--lines", 80, 1, 500)
                tags = [t.strip() for t in (tag_s or "").split(",") if t.strip()]
                if opts.offline or follow:
                    if follow and opts.json_mode:
                        def _emit_line(ln: str) -> None:
                            out.write(json.dumps({"line": ln}, ensure_ascii=False) + "\n")
                            out.flush()
                    else:
                        def _emit_line(ln: str) -> None:
                            out.write(ln + "\n")
                            out.flush()
                    res = offline_log_host(client, tags, level_s or "I", lines, follow=follow, on_line=_emit_line)
                    return EXIT_OK if follow else _emit_ok(res, opts, out)
                safe_tags, safe_level, safe_lines = validate_logcat_request(tags, level_s or "I", lines)
                code, data, emsg, _ = _call_online(
                    client,
                    "log.host",
                    extras={"tags": ",".join(safe_tags), "level": safe_level, "lines": str(safe_lines)},
                )
                return _emit_ok(data, opts, out) if code == EXIT_OK else _emit_error(code, emsg, opts, out, err)
            if act == "lsposed":
                lines_s, _ = _parse_flag(rest, ("-n", "--lines"))
                lines = _parse_int_opt(lines_s, "--lines", 80, 1, 500)
                return _emit_ok(offline_lsposed_log(client, lines=lines), opts, out)
            if act == "level":
                hv, rem = _parse_flag(rest, ("--host-verbose",))
                extras = {}
                if rem:
                    lvl = _parse_int_opt(rem[0], "level", 0, 0, 3)
                    extras["level"] = str(lvl)
                if hv is not None:
                    hv_norm = hv.strip().lower()
                    if hv_norm not in ALLOWED_HOST_VERBOSE:
                        raise HectlError(EXIT_BAD_ARGS, f"非法 --host-verbose 值：{hv}（可选 off/30m/2h）")
                    extras["host_verbose"] = hv_norm
                if not extras:
                    raise HectlError(EXIT_BAD_ARGS, "用法：hectl log level <0..3> [--host-verbose off|30m|2h]")
                code, data, emsg, _ = _call_online(client, "log.level", extras=extras)
                return _emit_ok(data, opts, out) if code == EXIT_OK else _emit_error(code, emsg, opts, out, err)
            if act == "clear":
                reason, _ = _parse_flag(rest, ("--reason",))
                code, data, emsg, _ = _call_online(client, "log.clear", arg=reason or "hectl_pc")
                return _emit_ok(data, opts, out) if code == EXIT_OK else _emit_error(code, emsg, opts, out, err)
            raise HectlError(EXIT_BAD_ARGS, f"未知 log 子命令：{act}")

        if cmd == "audit":
            denied_only, rest = _pop_bool_flag(sub_args, "--denied-only")
            limit_s, _ = _parse_flag(rest, ("-n", "--lines"))
            limit = _parse_int_opt(limit_s, "--lines", 100, 1, 100)
            extras = {"limit": str(limit)}
            if denied_only:
                extras["denied_only"] = "true"
            code, data, emsg, _ = _call_online(client, "audit.list", extras=extras)
            return _emit_ok(data, opts, out) if code == EXIT_OK else _emit_error(code, emsg, opts, out, err)

        if cmd == "host":
            if not sub_args:
                raise HectlError(EXIT_BAD_ARGS, "用法：hectl host <list|restart <pkg|regular>>")
            act = sub_args[0].lower()
            if act == "list":
                code, data, emsg, _ = _call_online(client, "host.list")
                return _emit_ok(data, opts, out) if code == EXIT_OK else _emit_error(code, emsg, opts, out, err)
            if act == "restart":
                if len(sub_args) < 2:
                    raise HectlError(EXIT_BAD_ARGS, "用法：hectl host restart <pkg|regular>")
                target = sub_args[1]
                if target in PROTECTED_PACKAGES:
                    raise HectlError(EXIT_DENIED, f"拒绝强停受保护或未授权宿主：{target}")
                if opts.offline:
                    return _emit_ok(offline_host_restart(client, target), opts, out)
                code, data, emsg, _ = _call_online(client, "host.restart", arg=target)
                return _emit_ok(data, opts, out) if code == EXIT_OK else _emit_error(code, emsg, opts, out, err)
            raise HectlError(EXIT_BAD_ARGS, f"未知 host 子命令：{act}")

        if cmd == "dexkit":
            if not sub_args:
                raise HectlError(EXIT_BAD_ARGS, "用法：hectl dexkit <status|clear>")
            act = sub_args[0].lower()
            if act == "status":
                code, data, emsg, _ = _call_online(client, "dexkit.status", arg=sub_args[1] if len(sub_args) > 1 else None)
            elif act == "clear":
                if len(sub_args) < 2:
                    raise HectlError(EXIT_BAD_ARGS, "用法：hectl dexkit clear <pkg|all>")
                code, data, emsg, _ = _call_online(client, "dexkit.clear", arg=sub_args[1])
            else:
                raise HectlError(EXIT_BAD_ARGS, f"未知 dexkit 子命令：{act}")
            return _emit_ok(data, opts, out) if code == EXIT_OK else _emit_error(code, emsg, opts, out, err)

        if cmd == "circuit":
            if not sub_args:
                raise HectlError(EXIT_BAD_ARGS, "用法：hectl circuit <list|reset <unitId>>")
            act = sub_args[0].lower()
            if act == "list":
                code, data, emsg, _ = _call_online(client, "circuit.list")
            elif act == "reset":
                if len(sub_args) < 2 or not UNIT_ID_RE.match(sub_args[1]):
                    raise HectlError(EXIT_BAD_ARGS, "用法：hectl circuit reset <unitId>")
                code, data, emsg, _ = _call_online(client, "circuit.reset", arg=sub_args[1])
            else:
                raise HectlError(EXIT_BAD_ARGS, f"未知 circuit 子命令：{act}")
            return _emit_ok(data, opts, out) if code == EXIT_OK else _emit_error(code, emsg, opts, out, err)

        if cmd == "zygisk":
            if not sub_args:
                raise HectlError(EXIT_BAD_ARGS, "用法：hectl zygisk <status|enable|disable>")
            act = sub_args[0].lower()
            if act not in ("status", "enable", "disable"):
                raise HectlError(EXIT_BAD_ARGS, f"未知 zygisk 子命令：{act}")
            if opts.offline or act in ("enable", "disable"):
                return _emit_ok(offline_zygisk(client, act), opts, out)
            code, data, emsg, _ = _call_online(client, "zygisk.status")
            return _emit_ok(data, opts, out) if code == EXIT_OK else _emit_error(code, emsg, opts, out, err)

        if cmd == "diag":
            if not sub_args or sub_args[0].lower() != "bundle":
                raise HectlError(EXIT_BAD_ARGS, "用法：hectl diag bundle [--format json|md] [-o <path>]")
            fmt, rest = _parse_flag(sub_args[1:], ("--format", "-f"), default="json")
            out_path, _ = _parse_flag(rest, ("-o", "--output"))
            fmt_norm = (fmt or "json").lower()
            if fmt_norm not in ("json", "md"):
                raise HectlError(EXIT_BAD_ARGS, f"不支持的诊断包格式：{fmt}（可选 json / md）")
            code, data, emsg, _ = _call_online(client, "diag.bundle", arg=fmt_norm)
            if code != EXIT_OK:
                return _emit_error(code, emsg, opts, out, err)
            if out_path:
                content = (
                    json.dumps(redact_value(data), ensure_ascii=False, indent=2)
                    if isinstance(data, (dict, list))
                    else redact_text(str(data))
                )
                with open(out_path, "w", encoding="utf-8") as fh:
                    fh.write(content)
                return _emit_ok({"ok": True, "format": fmt_norm, "exportedTo": out_path}, opts, out)
            return _emit_ok(data, opts, out, raw_text=(fmt_norm == "md"))

        if cmd == "xiaoai":
            if not sub_args or sub_args[0].lower() != "trace":
                raise HectlError(EXIT_BAD_ARGS, "用法：hectl xiaoai trace")
            code, data, emsg, _ = _call_online(client, "xiaoai.trace")
            return _emit_ok(data, opts, out) if code == EXIT_OK else _emit_error(code, emsg, opts, out, err)

        if cmd == "reminder":
            if not sub_args or sub_args[0].lower() != "dry-run":
                raise HectlError(EXIT_BAD_ARGS, "用法：hectl reminder dry-run [--date YYYY-MM-DD]")
            date_iso, _ = _parse_flag(sub_args[1:], ("--date",))
            if date_iso is not None and not DATE_ISO_RE.match(date_iso):
                raise HectlError(EXIT_BAD_ARGS, f"非法日期格式：{date_iso}（需要 YYYY-MM-DD）")
            code, data, emsg, _ = _call_online(client, "reminder.dry_run", arg=date_iso)
            return _emit_ok(data, opts, out) if code == EXIT_OK else _emit_error(code, emsg, opts, out, err)

        if cmd == "ui":
            if not sub_args:
                raise HectlError(EXIT_BAD_ARGS, "用法：hectl ui <open <route> | scenario <name>>")
            act = sub_args[0].lower()
            if act == "open":
                if len(sub_args) < 2:
                    raise HectlError(EXIT_BAD_ARGS, "用法：hectl ui open <route> [--tag TAG]")
                tag, _ = _parse_flag(sub_args[2:], ("--tag",))
                extras = {"tag": tag} if tag else {}
                code, data, emsg, _ = _call_online(client, "ui.open", arg=sub_args[1], extras=extras)
            elif act == "scenario":
                if len(sub_args) < 2:
                    raise HectlError(EXIT_BAD_ARGS, "用法：hectl ui scenario <name>")
                code, data, emsg, _ = _call_online(client, "ui.scenario", arg=sub_args[1])
            else:
                raise HectlError(EXIT_BAD_ARGS, f"未知 ui 子命令：{act}")
            return _emit_ok(data, opts, out) if code == EXIT_OK else _emit_error(code, emsg, opts, out, err)

        if cmd == "doctor":
            code, report = _run_doctor(client, opts)
            return _emit_result(report, code, opts, out)

        if cmd == "smoke":
            wait_s, rem = _parse_flag(sub_args, ("--wait", "-w"))
            if not rem:
                raise HectlError(EXIT_BAD_ARGS, "用法：hectl smoke <pkg|new|core> [--wait N]")
            wait_sec = float(_parse_int_opt(wait_s, "--wait", 4, 0, 30))
            code, report = _run_smoke(client, rem[0], wait_seconds=wait_sec, sleeper=sleeper)
            return _emit_result(report, code, opts, out)

        if cmd == "deploy":
            skip_build, rest = _pop_bool_flag(sub_args, "--skip-build")
            no_sync, rest = _pop_bool_flag(rest, "--no-sync")
            channel, _ = _parse_flag(rest, ("--channel", "-c"), default="private")
            code, report = _run_deploy(
                client,
                channel=(channel or "private").lower(),
                skip_build=skip_build,
                no_sync=no_sync,
                sleeper=sleeper,
            )
            return _emit_result(report, code, opts, out)

        return _emit_error(EXIT_BAD_ARGS, f"未知命令：{cmd}（可使用 --help 查看子命令）", opts, out, err)

    except HectlError as exc:
        return _emit_error(exc.code, exc.message, opts, out, err)
    except OSError as exc:
        return _emit_error(EXIT_ERROR, f"文件或系统错误：{exc}", opts, out, err)
    except Exception as exc:  # pragma: no cover - defensive JSON safety net
        return _emit_error(EXIT_ERROR, f"未预期错误：{type(exc).__name__}: {exc}", opts, out, err)
