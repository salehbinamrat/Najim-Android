import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

spec = importlib.util.spec_from_file_location("audit_dependencies",
    Path(__file__).with_name("audit-dependencies.py"))
audit = importlib.util.module_from_spec(spec)
spec.loader.exec_module(audit)


class DependencyAuditTest(unittest.TestCase):
    def test_valid_empty_results_and_advisory(self):
        self.assertEqual([{}, {"vulns": [{"id": "GHSA-test"}]}],
            audit.parse_batch(b'{"results":[{},{"vulns":[{"id":"GHSA-test"}]}]}', 2))
        self.assertEqual(([], ""), audit.parse_result({}))
        self.assertEqual((["GHSA-test"], "next"),
            audit.parse_result({"vulns": [{"id": "GHSA-test", "modified": "2026-01-01"}],
                                "next_page_token": "next"}))

    def test_bad_batch_envelopes_duplicate_keys_and_truncation(self):
        for data in (b'{"results":[]}', b'{"results":[{}],"error":"bad"}',
                     b'{"results":[{"vulns":[],"vulns":[]}]}', b'{"results":[{}]',
                     b'{"results":{}}'):
            with self.subTest(data=data), self.assertRaises(ValueError):
                audit.parse_batch(data, 1)

    def test_malformed_result_never_means_no_findings(self):
        for result in (None, {"error": "unavailable"}, {"vulns": None},
                       {"vulns": {}}, {"vulns": [{"id": ""}]},
                       {"vulns": [{"id": 1}]}, {"next_page_token": 3}):
            with self.subTest(result=result), self.assertRaises(ValueError):
                audit.parse_result(result)

    def test_pagination_preserves_package_and_findings(self):
        calls = []
        def query(items):
            calls.append(items)
            if len(calls) == 1:
                return [{"vulns": [{"id": "CVE-first"}], "next_page_token": "next"}, {}]
            return [{"vulns": [{"id": "GHSA-next"}]}]
        result = audit.scan([("org.example:first", "1.0"), ("org.example:second", "2.0")], query)
        self.assertEqual({("org.example:first", "1.0", "CVE-first"),
                          ("org.example:first", "1.0", "GHSA-next")}, result)
        self.assertEqual("next", calls[1][0]["page_token"])
        self.assertEqual("org.example:first", calls[1][0]["package"]["name"])
        self.assertEqual(1, len(calls[1]))

    def test_repeated_pagination_and_missing_results_fail(self):
        for query in (lambda items: [{"next_page_token": "same"}],
                      lambda items: []):
            with self.assertRaises(ValueError):
                audit.scan([("org.example:first", "1.0")], query)

    def test_unique_inventory_exact_coordinates_and_versions(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "components.tsv"
            path.write_text("org.example:one\t1.0\norg.example:two\t2.0-rc1\n")
            self.assertEqual(2, len(audit.read_components(path)))
            for text in ("", "org.example:one\t1.0\norg.example:one\t1.0\n",
                         "org:bad:extra\t1.0\n", "org:one\t1.+\n",
                         "org:one\t1.0-SNAPSHOT\n", "org:one\t[1,2)\n"):
                path.write_text(text)
                with self.assertRaises(ValueError):
                    audit.read_components(path)

    def test_failed_scan_replaces_stale_success_report(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "components.tsv"
            report = path.parent / "osv-results.json"
            path.write_text("org.example:one\t1.0\n")
            report.write_text('{"status":"no-known-findings"}')
            with patch.object(audit, "scan", side_effect=RuntimeError("unavailable")):
                with self.assertRaises(RuntimeError):
                    audit.audit(path)
            self.assertEqual("incomplete", json.loads(report.read_text())["status"])

    def test_redirect_is_rejected(self):
        with self.assertRaises(ValueError):
            audit.NoRedirect().redirect_request(None, None, 302, "", {}, "https://other.example/")
