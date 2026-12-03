import hashlib
import json
from pathlib import Path
import tempfile
import unittest

from verify_security_evidence import REQUIRED, verify, main


class SecurityEvidenceTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.inventory = self.root / "components.tsv"
        self.scopes = self.root / "scopes.tsv"
        self.report = self.root / "osv-results.json"
        self.inventory.write_text("org.example:sample\t1.0\n", encoding="utf-8")
        self.scopes.write_text("".join(scope + "\torg.example:sample\t1.0\n"
                                      for scope in sorted(REQUIRED)), encoding="utf-8")
        self.refresh_report()

    def refresh_report(self, **overrides):
        report = {"status": "no-known-findings", "findings": [], "components_checked": 1,
                  "inventory_sha256": hashlib.sha256(self.inventory.read_bytes()).hexdigest(),
                  "scopes_sha256": hashlib.sha256(self.scopes.read_bytes()).hexdigest()}
        report.update(overrides)
        self.report.write_text(json.dumps(report), encoding="utf-8")

    def test_complete_evidence(self):
        result = verify(self.root)
        self.assertEqual("passed", result["status"])
        self.assertEqual(17, result["scope_count"])

    def test_missing_scope_rejected_even_with_matching_hash(self):
        self.scopes.write_text("\n".join(self.scopes.read_text().splitlines()[1:]) + "\n")
        self.refresh_report()
        with self.assertRaisesRegex(ValueError, "scope"):
            verify(self.root)

    def test_unknown_scope_rejected(self):
        with self.scopes.open("a") as output:
            output.write("unknown\torg.example:sample\t1.0\n")
        self.refresh_report()
        with self.assertRaisesRegex(ValueError, "scope"):
            verify(self.root)

    def test_scope_union_must_match_inventory(self):
        self.inventory.write_text("org.example:sample\t1.0\norg.example:extra\t1.0\n")
        self.refresh_report(components_checked=2)
        with self.assertRaisesRegex(ValueError, "union"):
            verify(self.root)

    def test_stale_scope_digest_rejected(self):
        with self.scopes.open("a") as output:
            output.write("appBuildscript\torg.example:sample\t1.0\n")
        with self.assertRaisesRegex(ValueError, "digest"):
            verify(self.root)

    def test_stale_inventory_digest_rejected(self):
        self.refresh_report(inventory_sha256="0" * 64)
        with self.assertRaisesRegex(ValueError, "digest"):
            verify(self.root)

    def test_invalid_or_incomplete_report_rejected(self):
        for change in ({"status": "incomplete"}, {"findings": [{"id": "CVE"}]},
                       {"components_checked": 2}, {"components_checked": True}):
            self.refresh_report(**change)
            with self.assertRaises(ValueError):
                verify(self.root)

    def test_failed_validation_replaces_previous_evidence(self):
        main(self.root)
        self.refresh_report(status="incomplete")
        with self.assertRaises(ValueError):
            main(self.root)
        self.assertEqual("incomplete", json.loads((self.root / "security-evidence.json").read_text())["status"])
