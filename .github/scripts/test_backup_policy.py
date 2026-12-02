"""Source policy gate for both Android backup configuration formats."""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

A = "{http://schemas.android.com/apk/res/android}"
MAIN = Path(__file__).resolve().parents[2] / "app" / "src" / "main"
DOMAINS = {"root", "file", "database", "sharedpref", "external",
           "device_root", "device_file", "device_database", "device_sharedpref"}


def validate_exclusions(section):
    children = list(section)
    if len(children) != len(DOMAINS):
        raise ValueError("Expected exactly one exclusion per supported domain")
    actual = set()
    for node in children:
        if (node.tag != "exclude" or set(node.attrib) != {"domain", "path"} or
                node.get("path") != "." or len(node) != 0):
            raise ValueError("Unexpected backup rule")
        actual.add(node.get("domain"))
    if actual != DOMAINS:
        raise ValueError("Missing or unknown backup domain")


def validate_modern(root):
    if root.tag != "data-extraction-rules" or [child.tag for child in root] != [
            "cloud-backup", "device-transfer"]:
        raise ValueError("Expected cloud and device transfer sections")
    for section in root:
        validate_exclusions(section)


class BackupPolicyTest(unittest.TestCase):
    def test_manifest_references_exact_policies(self):
        root = ET.parse(MAIN / "AndroidManifest.xml").getroot()
        app = root.find("application")
        self.assertEqual("false", app.get(A + "allowBackup"))
        self.assertEqual("@xml/backup_exclusions", app.get(A + "fullBackupContent"))
        self.assertEqual("@xml/data_extraction_exclusions", app.get(A + "dataExtractionRules"))
        self.assertNotIn(A + "backupAgent", app.attrib)

    def test_legacy_excludes_every_supported_domain(self):
        root = ET.parse(MAIN / "res/xml/backup_exclusions.xml").getroot()
        self.assertEqual("full-backup-content", root.tag)
        validate_exclusions(root)

    def test_modern_excludes_every_domain_in_both_modes(self):
        root = ET.parse(MAIN / "res/xml/data_extraction_exclusions.xml").getroot()
        validate_modern(root)

    def test_missing_device_transfer_or_domain_is_rejected(self):
        root = ET.parse(MAIN / "res/xml/data_extraction_exclusions.xml").getroot()
        root.remove(root.find("device-transfer"))
        with self.assertRaises(ValueError):
            validate_modern(root)
        section = root.find("cloud-backup")
        section.remove(section[0])
        with self.assertRaises(ValueError):
            validate_exclusions(section)

    def test_partial_path_include_or_duplicate_is_rejected(self):
        for attribute, value in (("path", "some-file"), ("domain", "file")):
            root = ET.parse(MAIN / "res/xml/backup_exclusions.xml").getroot()
            root[0].set(attribute, value)
            with self.assertRaises(ValueError):
                validate_exclusions(root)
        root = ET.parse(MAIN / "res/xml/backup_exclusions.xml").getroot()
        root[0].tag = "include"
        with self.assertRaises(ValueError):
            validate_exclusions(root)
