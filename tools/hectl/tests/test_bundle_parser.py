# SPDX-License-Identifier: GPL-3.0-or-later
import os
import sys
import unittest

_TESTS_DIR = os.path.dirname(os.path.abspath(__file__))
_TOOLS_DIR = os.path.abspath(os.path.join(_TESTS_DIR, "..", ".."))
if _TOOLS_DIR not in sys.path:
    sys.path.insert(0, _TOOLS_DIR)

from hectl import EXIT_DENIED, EXIT_ERROR, EXIT_OK, EXIT_UNAVAILABLE
from hectl.bundle import parse_bundle_response


class BundleParserTest(unittest.TestCase):
    def test_parse_ping_ok(self):
        raw = (
            'Result: Bundle[{format=json, payload={"ok":true,"channel":"private",'
            '"logLevel":"INFO","logLevelIndex":0,"allowedCommands":["ping","health"]}, '
            'ok=true, ts=1798555254396, code=0}]'
        )
        res = parse_bundle_response(raw)
        self.assertTrue(res.ok)
        self.assertEqual(res.code, EXIT_OK)
        self.assertEqual(res.data["channel"], "private")
        self.assertEqual(res.data["allowedCommands"], ["ping", "health"])
        self.assertEqual(res.ts, 1798555254396)

    def test_parse_policy_denied(self):
        raw = (
            'Result: Bundle[{format=json, payload={"ok":false,"code":3,'
            '"error":"拒绝执行（arbitrary_shell_forbidden）"}, ok=false, ts=123, code=3, '
            'error={"ok":false,"code":3,"error":"拒绝执行（arbitrary_shell_forbidden）"}}]'
        )
        res = parse_bundle_response(raw)
        self.assertFalse(res.ok)
        self.assertEqual(res.code, EXIT_DENIED)
        self.assertIn("arbitrary_shell_forbidden", res.error)

    def test_parse_multiline_markdown_payload(self):
        raw = (
            "Result: Bundle[{format=text, payload=# HyperEnhanced 诊断报告\n"
            "## 主进程日志 (2)\n"
            "```text\n"
            "1798 I/CLI: params={arg=a, b=c}, ok=true\n"
            "```\n"
            ", ok=true, ts=1798555389773, code=0}]"
        )
        res = parse_bundle_response(raw)
        self.assertTrue(res.ok)
        self.assertEqual(res.code, EXIT_OK)
        self.assertEqual(res.format, "text")
        self.assertIn("HyperEnhanced 诊断报告", res.data)

    def test_parse_security_exception(self):
        res = parse_bundle_response(
            "", "java.lang.SecurityException: Permission Denial: reading provider"
        )
        self.assertFalse(res.ok)
        self.assertEqual(res.code, EXIT_DENIED)

    def test_parse_unknown_authority(self):
        res = parse_bundle_response("", "Could not find provider: com.hyper.enhanced.debug")
        self.assertFalse(res.ok)
        self.assertEqual(res.code, EXIT_UNAVAILABLE)

    def test_parse_unrecognized_output(self):
        res = parse_bundle_response("garbage output", "", returncode=0)
        self.assertFalse(res.ok)
        self.assertEqual(res.code, EXIT_ERROR)


if __name__ == "__main__":
    unittest.main()
