import hashlib
from pathlib import Path
import tempfile
import unittest

from field_preflight import candidate, device_info, preflight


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
        values = iter(["35", "arm64-v8a", "16384"])
        result = preflight(self.path, self.sha, lambda *args: next(values))
        self.assertEqual("preflight-only", result["status"])
        self.assertEqual("pending", result["field_acceptance"])
        self.assertEqual({"sdk": 35, "required_abi": "arm64-v8a", "page_size": 16384}, result["device"])

    def test_invalid_hash_does_not_contact_device(self):
        def forbidden(*args):
            self.fail("Device read after failed digest")
        with self.assertRaises(ValueError):
            preflight(self.path, "0" * 64, forbidden)
