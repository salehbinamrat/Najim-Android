import hashlib
from pathlib import Path
import tempfile
import unittest
import warnings
import zipfile

from apk_size_budget import audit, category, measure, BUDGET_MIB


def fixture(path):
    with zipfile.ZipFile(path, "w", compression=zipfile.ZIP_DEFLATED) as apk:
        apk.writestr("AndroidManifest.xml", b"manifest")
        apk.writestr("classes.dex", b"dex" * 100)
        apk.writestr("classes2.dex", b"secondary")
        apk.writestr("lib/arm64-v8a/sample.so", b"native")
        apk.writestr("assets/model", b"model")
        apk.writestr("resources.arsc", b"res")
        apk.writestr("META-INF/test", b"metadata")


class SizeBudgetTest(unittest.TestCase):
    def test_actual_size_hash_and_category_totals(self):
        with tempfile.TemporaryDirectory() as temp:
            apk = Path(temp) / "test.apk"
            fixture(apk)
            result = measure(apk, apk.stat().st_size)
            self.assertEqual([], result["errors"])
            self.assertEqual(apk.stat().st_size, result["apk_bytes"])
            self.assertEqual(hashlib.sha256(apk.read_bytes()).hexdigest(), result["sha256"])
            self.assertEqual(2, result["categories"]["dex"]["entries"])
            self.assertEqual(309, result["categories"]["dex"]["uncompressed_bytes"])
            self.assertEqual(5, result["categories"]["assets"]["uncompressed_bytes"])
            self.assertGreater(result["zip_and_signing_overhead_bytes"], 0)
            self.assertEqual(result["apk_bytes"], result["compressed_payload_bytes"] +
                             result["zip_and_signing_overhead_bytes"])

    def test_limit_plus_one_rejected_before_zip_parsing(self):
        with tempfile.TemporaryDirectory() as temp:
            apk = Path(temp) / "large.apk"
            apk.write_bytes(b"x" * 101)
            result = measure(apk, 100)
            self.assertTrue(result["errors"])
            self.assertNotIn("categories", result)

    def test_exact_four_variants_and_distinct_budgets(self):
        with tempfile.TemporaryDirectory() as temp:
            directory = Path(temp)
            for variant in BUDGET_MIB["release"]:
                fixture(directory / f"Najim-{variant}-release-unsigned.apk")
            result = audit(directory, "release")
            self.assertEqual("passed", result["status"])
            self.assertEqual(4, len(result["variants"]))
            (directory / "Najim-full-arm32-release-unsigned.apk").unlink()
            fixture(directory / "foreign.apk")
            result = audit(directory, "release")
            self.assertEqual("failed", result["status"])
            self.assertTrue(any("Missing APK" in x for x in result["errors"]))
            self.assertTrue(any("Unexpected APK" in x for x in result["errors"]))

    def test_duplicate_entries_and_missing_payload_fail(self):
        with tempfile.TemporaryDirectory() as temp:
            apk = Path(temp) / "test.apk"
            with warnings.catch_warnings():
                warnings.simplefilter("ignore", UserWarning)
                with zipfile.ZipFile(apk, "w") as archive:
                    archive.writestr("classes.dex", b"one")
                    archive.writestr("classes.dex", b"two")
            result = measure(apk, 10000)
            self.assertTrue(any("Duplicate" in x for x in result["errors"]))
            self.assertTrue(any("manifest" in x for x in result["errors"]))
            self.assertTrue(any("native" in x for x in result["errors"]))

    def test_invalid_zip_and_dex_categories(self):
        with tempfile.TemporaryDirectory() as temp:
            apk = Path(temp) / "test.apk"
            apk.write_bytes(b"invalid")
            self.assertTrue(measure(apk, 100)["errors"])
        self.assertEqual("dex", category("classes10.dex"))
        self.assertEqual("assets", category("assets/classes.dex"))
        self.assertEqual("other", category("classes1.dex"))
