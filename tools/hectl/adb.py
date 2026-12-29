# SPDX-License-Identifier: GPL-3.0-or-later
"""Cross-platform ADB client wrapper with strict POSIX quoting and injectable runner."""

from __future__ import annotations

import os
import shutil
import subprocess
from dataclasses import dataclass
from typing import Callable, Dict, List, Optional, Sequence, Tuple

from . import EXIT_ERROR, EXIT_UNAVAILABLE
from .bundle import IpcCallResult, parse_bundle_response
from .constants import DEFAULT_AUDIT_SOURCE, PROVIDER_URI


def quote_posix(value: str) -> str:
    return "'" + value.replace("'", "'\\''") + "'"


@dataclass
class ExecResult:
    returncode: int
    stdout: str
    stderr: str


class HectlError(Exception):
    def __init__(self, code: int, message: str):
        super().__init__(message)
        self.code = code
        self.message = message


CommandRunner = Callable[[Sequence[str], float], ExecResult]


def default_runner(args: Sequence[str], timeout: float = 30.0) -> ExecResult:
    try:
        proc = subprocess.run(
            list(args),
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=timeout,
            check=False,
        )
        return ExecResult(proc.returncode, proc.stdout, proc.stderr)
    except subprocess.TimeoutExpired:
        return ExecResult(124, "", f"命令超时（>{timeout:.0f}s）")
    except FileNotFoundError:
        return ExecResult(127, "", f"未找到可执行文件：{args[0]}")


class AdbClient:
    def __init__(
        self,
        serial: Optional[str] = None,
        runner: CommandRunner = default_runner,
        adb_bin: Optional[str] = None,
    ):
        self._explicit_serial = (serial or "").strip() or None
        self._runner = runner
        self._adb_bin = adb_bin or shutil.which("adb") or "adb"
        self._resolved_serial: Optional[str] = None

    def has_adb(self) -> bool:
        return bool(self._adb_bin and (shutil.which(self._adb_bin) or os.path.isfile(self._adb_bin)))

    def list_devices(self) -> List[Tuple[str, str]]:
        res = self._runner([self._adb_bin, "devices"], 10.0)
        if res.returncode != 0:
            raise HectlError(
                EXIT_UNAVAILABLE,
                res.stderr.strip() or res.stdout.strip() or "adb devices 执行失败",
            )
        devices: List[Tuple[str, str]] = []
        for line in res.stdout.splitlines()[1:]:
            line = line.strip()
            if not line:
                continue
            parts = line.split()
            if len(parts) >= 2:
                devices.append((parts[0], parts[1]))
        return devices

    def resolve_serial(self) -> str:
        if self._resolved_serial:
            return self._resolved_serial
        candidate = (
            self._explicit_serial
            or os.environ.get("ANDROID_SERIAL", "").strip()
            or os.environ.get("HECTL_SERIAL", "").strip()
            or None
        )
        if candidate:
            state_res = self._runner([self._adb_bin, "-s", candidate, "get-state"], 10.0)
            if state_res.returncode != 0 or state_res.stdout.strip() != "device":
                raise HectlError(
                    EXIT_UNAVAILABLE,
                    f"目标设备不可用：{candidate}（{state_res.stderr.strip() or state_res.stdout.strip() or 'offline'}）",
                )
            self._resolved_serial = candidate
            return candidate

        devices = self.list_devices()
        online = [s for s, st in devices if st == "device"]
        if not online:
            detail = ", ".join(f"{s}({st})" for s, st in devices) or "无"
            raise HectlError(EXIT_UNAVAILABLE, f"未检测到在线 ADB 设备（当前列表：{detail}）")
        if len(online) > 1:
            raise HectlError(
                EXIT_UNAVAILABLE,
                f"检测到多台在线设备 ({', '.join(online)})，请使用 --serial <id> 或 ANDROID_SERIAL 指定",
            )
        self._resolved_serial = online[0]
        return online[0]

    def _base_cmd(self) -> List[str]:
        return [self._adb_bin, "-s", self.resolve_serial()]

    def shell(self, command: str, timeout: float = 30.0) -> ExecResult:
        return self._runner(self._base_cmd() + ["shell", command], timeout)

    def su(self, command: str, timeout: float = 30.0) -> ExecResult:
        return self.shell(f"su -c {quote_posix(command)}", timeout=timeout)

    def content_call(
        self,
        method: str,
        arg: Optional[str] = None,
        extras: Optional[Dict[str, str]] = None,
        timeout: float = 30.0,
    ) -> IpcCallResult:
        parts = [
            "content",
            "call",
            "--uri",
            quote_posix(PROVIDER_URI),
            "--method",
            quote_posix(method),
        ]
        if arg is not None and arg != "":
            parts.extend(["--arg", quote_posix(arg)])
        merged_extras = dict(extras or {})
        merged_extras.setdefault("source", DEFAULT_AUDIT_SOURCE)
        for key, value in merged_extras.items():
            parts.extend(["--extra", quote_posix(f"{key}:s:{value}")])
        res = self.shell(" ".join(parts), timeout=timeout)
        return parse_bundle_response(res.stdout, res.stderr, res.returncode)

    def install_apk(self, apk_path: str, timeout: float = 120.0) -> ExecResult:
        if not os.path.isfile(apk_path):
            raise HectlError(EXIT_ERROR, f"APK 不存在：{apk_path}")
        return self._runner(self._base_cmd() + ["install", "-r", apk_path], timeout)

    def stream_logcat(
        self,
        tags: Sequence[str],
        level: str,
        lines: int,
        follow: bool,
        on_line: Callable[[str], None],
    ) -> int:
        serial = self.resolve_serial()
        filters = [f"{t}:{level}" for t in sorted(set(tags))] + ["*:S"]
        cmd = [self._adb_bin, "-s", serial, "logcat", "-v", "time"]
        if follow:
            cmd.extend(["-T", str(lines)])
        else:
            cmd.extend(["-d", "-t", str(lines)])
        cmd.extend(filters)
        if not follow:
            res = self._runner(cmd, 20.0)
            if res.returncode != 0:
                raise HectlError(EXIT_ERROR, res.stderr.strip() or "logcat 读取失败")
            for line in res.stdout.splitlines():
                on_line(line)
            return 0

        proc = subprocess.Popen(
            cmd,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            text=True,
            encoding="utf-8",
            errors="replace",
            bufsize=1,
        )
        try:
            assert proc.stdout is not None
            for line in proc.stdout:
                on_line(line.rstrip("\r\n"))
            return proc.wait()
        except KeyboardInterrupt:
            proc.terminate()
            try:
                proc.wait(timeout=3)
            except subprocess.TimeoutExpired:
                proc.kill()
            return 0
