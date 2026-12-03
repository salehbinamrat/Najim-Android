import hashlib
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import subprocess

from field_preflight import candidate, device_info, preflight, adb_read, DEVICE_QUERY, INSTALLED_QUERY


class FieldPreflightTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.path = Path(temp.name) / "Najim-full-arm64-debug.apk"
        self.path.write_bytes(b"synthetic test bytes")
        self.sha = hashlib.sha256(self.path.read_bytes()).hexdigest()

    def test_matching_hash(self):
        self.assertEqual(candidate(self.path, self.sha.upper())["architecture"], "arm64")

    def test_wrong_digest(self):
        with self.assertRaisesRegex(ValueError, "mismatch"):
            candidate(self.path, "0" * 64)

    def test_unsigned_name_rejected(self):
        path = self.path.with_name("Najim-full-arm64-release-unsigned.apk")
        path.write_bytes(self.path.read_bytes())
        with self.assertRaises(ValueError):
            candidate(path, self.sha)

    def test_abi_compatibility(self):
        self.assertEqual(device_info("35", "arm64-v8a,armeabi-v7a", "16384", "arm32")["page_size"], 16384)
        with self.assertRaisesRegex(ValueError, "ABI"):
            device_info("35", "arm64-v8a", "4096", "arm32")

    def test_invalid_metadata(self):
        for sdk, abis, page in [("23", "arm64-v8a", "4096"), ("35", "arm64-v8a", "0"),
                               ("35", "arm64-v8a,arm64-v8a", "4096"),
                               ("35", "arm64-v8a\nprivate", "4096")]:
            with self.subTest(sdk=sdk, abis=abis, page=page):
                with self.assertRaises(ValueError):
                    device_info(sdk, abis, page, "arm64")

    def test_preflight_is_not_acceptance(self):
        result = preflight(self.path, self.sha, lambda: "35\narm64-v8a\n16384\n")
        self.assertEqual("preflight-only", result["status"])
        self.assertEqual("pending", result["field_acceptance"])
        self.assertEqual({"sdk": 35, "required_abi": "arm64-v8a", "page_size": 16384}, result["device"])

    def test_invalid_hash_does_not_contact_device(self):
        def forbidden(*args):
            self.fail("Device read after failed digest")
        with self.assertRaises(ValueError):
            preflight(self.path, "0" * 64, forbidden)

    def test_one_device_snapshot(self):
        with patch("field_preflight.subprocess.run") as run:
            run.return_value.stdout = "35\narm64-v8a\n16384\n"
            result = preflight(self.path, self.sha, adb_read)
            self.assertEqual(16384, result["device"]["page_size"])
            run.assert_called_once_with(["adb", "shell", "-T", DEVICE_QUERY],
                                        capture_output=True, text=True, timeout=15, check=True)

    def test_partial_or_extra_metadata_rejected(self):
        for raw in ("35\narm64-v8a\n", "35\narm64-v8a\n16384\nextra\n",
                    "35\n\n16384\n", "35\narm64-v8a\n16384\n\n"):
            with self.subTest(raw=raw), self.assertRaises(ValueError):
                preflight(self.path, self.sha, lambda: raw)

    def test_failed_adb_does_not_disclose_output(self):
        with patch("field_preflight.subprocess.run",
                   side_effect=subprocess.CalledProcessError(1, ["adb"], stderr="private")):
            with self.assertRaisesRegex(ValueError, "^ADB unavailable, unauthorized, ambiguous or timed out$"):
                preflight(self.path, self.sha, adb_read)

    def test_timeout_rejected(self):
        with patch("field_preflight.subprocess.run",
                   side_effect=subprocess.TimeoutExpired(["adb"], 15)):
            with self.assertRaisesRegex(ValueError, "timed out"):
                preflight(self.path, self.sha, adb_read)

    def test_installed_digest_matches(self):
        raw = "35\narm64-v8a\n16384\n" + self.sha + "  -\n"
        with patch("field_preflight.subprocess.run") as run:
            run.return_value.stdout = raw
            result = preflight(self.path, self.sha, installed=True)
            self.assertEqual({"user": 0, "package": "com.najim.android",
                              "sha256": self.sha, "matches": True}, result["installed_apk"])
            self.assertEqual("pending", result["field_acceptance"])
            run.assert_called_once_with(["adb", "shell", "-T", INSTALLED_QUERY],
                                        capture_output=True, text=True, timeout=15, check=True)

    def test_wrong_installed_digest(self):
        with self.assertRaisesRegex(ValueError, "Installed APK digest"):
            preflight(self.path, self.sha,
                      lambda: "35\narm64-v8a\n16384\n" + "0" * 64 + "  -\n",
                      installed=True)

    def test_installed_evidence_rejects_missing_or_extra_lines(self):
        for tail in ("", self.sha + "  -\nextra\n", self.sha + "  /private/path\n",
                     "not-a-digest  -\n"):
            with self.subTest(tail=tail), self.assertRaises(ValueError):
                preflight(self.path, self.sha,
                          lambda: "35\narm64-v8a\n16384\n" + tail, installed=True)

    def test_installed_option_preserves_default_preflight(self):
        result = preflight(self.path, self.sha, lambda: "35\narm64-v8a\n16384\n")
        self.assertNotIn("installed_apk", result)

    def test_installed_adb_failure_is_sanitized(self):
        with patch("field_preflight.subprocess.run",
                   side_effect=subprocess.CalledProcessError(1, ["adb"], stderr="private path")):
            with self.assertRaisesRegex(ValueError, "^ADB unavailable, unauthorized, ambiguous or timed out$"):
                preflight(self.path, self.sha, installed=True)
