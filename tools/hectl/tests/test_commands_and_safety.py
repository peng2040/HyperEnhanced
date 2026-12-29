# SPDX-License-Identifier: GPL-3.0-or-later
import io
import json
import os
import sys
import tempfile
import unittest
from typing import Dict, List, Sequence, Tuple

_TESTS_DIR = os.path.dirname(os.path.abspath(__file__))
_TOOLS_DIR = os.path.abspath(os.path.join(_TESTS_DIR, "..", ".."))
if _TOOLS_DIR not in sys.path:
    sys.path.insert(0, _TOOLS_DIR)

from hectl import EXIT_BAD_ARGS, EXIT_DENIED, EXIT_DRIFT, EXIT_OK, EXIT_UNAVAILABLE
from hectl.adb import AdbClient, ExecResult
from hectl.commands import dispatch


class FakeRunner:
    def __init__(self, devices_out: str = "List of devices attached\nMOCK001\tdevice\n"):
        self.devices_out = devices_out
        self.calls: List[List[str]] = []
        self.handler = None

    def __call__(self, args: Sequence[str], timeout: float = 30.0) -> ExecResult:
        cmd_list = list(args)
        self.calls.append(cmd_list)
        if cmd_list[1:2] == ["devices"]:
            return ExecResult(0, self.devices_out, "")
        if len(cmd_list) >= 4 and cmd_list[3] == "get-state":
            return ExecResult(0, "device\n", "")
        if self.handler is not None:
            return self.handler(cmd_list)
        return ExecResult(0, "", "")


class CommandsAndSafetyTest(unittest.TestCase):
    def _exec_json(self, argv: List[str], runner: FakeRunner, sleeper=lambda _: None):
        stdout = io.StringIO()
        stderr = io.StringIO()
        client = AdbClient(runner=runner, adb_bin="adb")
        rc = dispatch(argv, adb=client, stdout=stdout, stderr=stderr, sleeper=sleeper)
        data = json.loads(stdout.getvalue().strip())
        return rc, data

    def test_forbidden_exec_and_shell_commands_denied(self):
        runner = FakeRunner()
        for bad in ("exec", "shell", "sh", "su", "cmd", "eval", "raw"):
            rc, data = self._exec_json([bad, "id", "--json"], runner)
            self.assertEqual(rc, EXIT_DENIED)
            self.assertFalse(data["ok"])
            self.assertEqual(data["code"], EXIT_DENIED)
        self.assertEqual(len(runner.calls), 0)

    def test_protected_packages_restart_denied(self):
        runner = FakeRunner()
        for pkg in ("system", "android", "com.android.systemui", "com.hyper.enhanced"):
            rc, data = self._exec_json(["host", "restart", pkg, "--json"], runner)
            self.assertEqual(rc, EXIT_DENIED)
            self.assertFalse(data["ok"])
        self.assertEqual(len(runner.calls), 0)

    def test_disallowed_logcat_tag_denied(self):
        runner = FakeRunner()
        rc, data = self._exec_json(["log", "host", "--tag", "EvilTag", "--json"], runner)
        self.assertEqual(rc, EXIT_DENIED)
        self.assertFalse(data["ok"])
        self.assertEqual(len(runner.calls), 0)

    def test_log_level_bounds_validation(self):
        runner = FakeRunner()
        rc, data = self._exec_json(["log", "level", "9", "--json"], runner)
        self.assertEqual(rc, EXIT_BAD_ARGS)
        self.assertFalse(data["ok"])

    def test_no_device_returns_clean_json_exit_4(self):
        runner = FakeRunner(devices_out="List of devices attached\n\n")
        rc, data = self._exec_json(["doctor", "--json"], runner)
        self.assertEqual(rc, EXIT_UNAVAILABLE)
        self.assertFalse(data["ok"])
        self.assertEqual(data["code"], EXIT_UNAVAILABLE)

    def test_switch_get_and_set_online(self):
        runner = FakeRunner()

        def handler(cmd: List[str]) -> ExecResult:
            joined = " ".join(cmd)
            if "switch.get" in joined:
                return ExecResult(
                    0,
                    'Result: Bundle[{format=json, payload={"key":"globalEnabled","value":true}, ok=true, ts=1, code=0}]',
                    "",
                )
            if "switch.set" in joined:
                return ExecResult(
                    0,
                    'Result: Bundle[{format=json, payload={"ok":true,"key":"coolapkBlockSelfUpdate","value":true,"synced":true}, ok=true, ts=2, code=0}]',
                    "",
                )
            return ExecResult(1, "", "unexpected")

        runner.handler = handler
        rc, data = self._exec_json(["switch", "get", "globalEnabled", "--json"], runner)
        self.assertEqual(rc, EXIT_OK)
        self.assertTrue(data["data"]["value"])

        rc, data = self._exec_json(["switch", "set", "coolapkBlockSelfUpdate", "true", "--json"], runner)
        self.assertEqual(rc, EXIT_OK)
        self.assertTrue(data["data"]["synced"])

    def test_offline_config_diff_detects_drift_exit_5(self):
        runner = FakeRunner()
        runner.handler = lambda cmd: ExecResult(
            0,
            "\n".join([
                "CFG:system|OK|5699|100|aaaa",
                "CFG:com.android.systemui:ce|OK|5699|100|aaaa",
                "CFG:com.android.systemui:de|OK|1360|50|bbbb",
                "CFG:com.coolapk.market:ce|MISSING|0|0|-",
            ]),
            "",
        )
        rc, data = self._exec_json(["config", "diff", "--offline", "--json"], runner)
        self.assertEqual(rc, EXIT_DRIFT)
        self.assertFalse(data["ok"])
        self.assertTrue(data["data"]["drift"])

    def test_doctor_aggregates_online_health_and_config_diff(self):
        runner = FakeRunner()

        def handler(cmd: List[str]) -> ExecResult:
            joined = " ".join(cmd)
            if "MODEL=" in joined:
                return ExecResult(
                    0,
                    "\n".join([
                        "MODEL=M332BF",
                        "DEVICE=warsaw",
                        "HYPEROS=OS4.0",
                        "ANDROID=17",
                        "SDK=37",
                        "SELF_VER=1.1.0-RC1",
                        "SELF_CODE=5",
                        "HAS_PROVIDER=true",
                    ]),
                    "",
                )
            if "content call" in joined and "'health'" in joined:
                payload = json.dumps({
                    "missingScopes": [],
                    "zygisk": {"state": "NOT_INSTALLED"},
                    "hosts": [{"packageName": "com.coolapk.market", "state": "OK", "circuitBroken": False, "errors": []}],
                })
                return ExecResult(0, f"Result: Bundle[{{format=json, payload={payload}, ok=true, ts=1, code=0}}]", "")
            if "CFG:" in joined:
                return ExecResult(
                    0,
                    "CFG:system|OK|5699|100|aaaa\nCFG:com.coolapk.market:ce|OK|5699|100|aaaa\n",
                    "",
                )
            return ExecResult(0, "", "")

        runner.handler = handler
        rc, data = self._exec_json(["doctor", "--json"], runner)
        self.assertEqual(rc, EXIT_OK)
        self.assertTrue(data["data"]["ok"])
        self.assertEqual(data["data"]["healthSource"], "online")

    def test_smoke_checks_pid_status_and_cache(self):
        runner = FakeRunner()

        def handler(cmd: List[str]) -> ExecResult:
            joined = " ".join(cmd)
            if "pidof" in joined:
                return ExecResult(0, "6202\n", "")
            if "emit_kv" in joined:
                return ExecResult(
                    0,
                    'KV:com.coolapk.market={"unitId":"coolapk_purifier","state":"OK","ok":true,"initCostMs":16,"circuitBroken":false}\n',
                    "",
                )
            if "coolapk_purifier_resolver_cache.json" in joined:
                return ExecResult(0, "1\n", "")
            return ExecResult(0, "", "")

        runner.handler = handler
        rc, data = self._exec_json(["smoke", "com.coolapk.market", "--wait", "0", "--json"], runner)
        self.assertEqual(rc, EXIT_OK)
        self.assertEqual(data["data"]["results"][0]["pid"], "6202")
        self.assertTrue(data["data"]["results"][0]["cachePresent"]["coolapk_purifier_resolver_cache.json"])

    def test_deploy_retries_cold_start_prefs_race(self):
        runner = FakeRunner()
        sync_calls = {"n": 0}

        def handler(cmd: List[str]) -> ExecResult:
            joined = " ".join(cmd)
            if "install" in cmd:
                return ExecResult(0, "Performing Streamed Install\nSuccess\n", "")
            if "config.sync" in joined:
                sync_calls["n"] += 1
                if sync_calls["n"] == 1:
                    return ExecResult(
                        0,
                        'Result: Bundle[{format=json, payload={"ok":false,"code":1,'
                        '"error":"mt: lateinit property prefsDataSource has not been initialized"}, '
                        'ok=false, ts=1, code=1}]',
                        "",
                    )
                return ExecResult(
                    0,
                    'Result: Bundle[{format=json, payload={"ok":true,"target":"all"}, ok=true, ts=2, code=0}]',
                    "",
                )
            return ExecResult(0, "", "")

        runner.handler = handler
        apk_path = os.path.join(_TOOLS_DIR, "..", "APKS", "HyperEnhanced-private-stable.apk")
        created_tmp = False
        if not os.path.isfile(apk_path):
            os.makedirs(os.path.dirname(apk_path), exist_ok=True)
            with open(apk_path, "wb") as fh:
                fh.write(b"PK")
            created_tmp = True
        try:
            rc, data = self._exec_json(["deploy", "--skip-build", "--json"], runner, sleeper=lambda _: None)
            self.assertEqual(rc, EXIT_OK)
            self.assertTrue(data["data"]["syncOk"])
            self.assertEqual(data["data"]["syncAttempts"], 2)
        finally:
            if created_tmp and os.path.exists(apk_path):
                os.remove(apk_path)


if __name__ == "__main__":
    unittest.main()
