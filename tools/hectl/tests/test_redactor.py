# SPDX-License-Identifier: GPL-3.0-or-later
import os
import sys
import unittest

_TESTS_DIR = os.path.dirname(os.path.abspath(__file__))
_TOOLS_DIR = os.path.abspath(os.path.join(_TESTS_DIR, "..", ".."))
if _TOOLS_DIR not in sys.path:
    sys.path.insert(0, _TOOLS_DIR)

from hectl.redactor import redact_text, redact_value


class RedactorTest(unittest.TestCase):
    def test_redacts_tokens_cookies_and_paths(self):
        raw = (
            "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.abc "
            "access_token=superSecret123 cookie='sid=xyz' "
            "https://example.edu/schedule.ics?token=abc999&term=1 "
            "/data/user/0/com.miui.voiceassist/files/CourseData.xml "
            "user@example.com"
        )
        out = redact_text(raw)
        self.assertNotIn("eyJhbGciOiJIUzI1NiJ9", out)
        self.assertNotIn("superSecret123", out)
        self.assertNotIn("abc999", out)
        self.assertNotIn("user@example.com", out)
        self.assertIn("/data/user/<uid>/", out)
        self.assertIn("<REDACTED>", out)
        self.assertIn("<email>", out)

    def test_redact_nested_structure(self):
        data = {"url": "https://a.com/x.ics?k=1", "items": ["token=mySecret"]}
        out = redact_value(data)
        self.assertIn("?<REDACTED>", out["url"])
        self.assertNotIn("mySecret", out["items"][0])

    def test_truncates_long_text(self):
        out = redact_text("a" * 200, max_chars=50)
        self.assertTrue(out.endswith("...<truncated>"))
        self.assertEqual(len(out), 50 + len("...<truncated>"))


if __name__ == "__main__":
    unittest.main()
