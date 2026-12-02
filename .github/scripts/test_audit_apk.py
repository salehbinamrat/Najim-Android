import struct
import unittest
import xml.etree.ElementTree as ET

from audit_apk import elf_info, inspect_manifest, inspect_native, REQUIRED_PERMISSIONS
import tempfile
import zipfile
from pathlib import Path


def manifest(extra="", components="", backup="false"):
    permissions = "".join(f'<uses-permission android:name="{p}"/>' for p in REQUIRED_PERMISSIONS)
    return ET.fromstring('<manifest xmlns:android="http://schemas.android.com/apk/res/android" '
                         'package="com.najim.android">' + permissions + extra +
                         '<uses-feature android:name="android.hardware.microphone" android:required="false"/>' +
                         '<uses-feature android:name="android.hardware.camera" android:required="false"/>' +
                         '<uses-feature android:name="android.hardware.camera.any" android:required="false"/>' +
                         f'<application android:allowBackup="{backup}" android:icon="@mipmap/ic_launcher" '
                         'android:fullBackupContent="@xml/backup_exclusions" '
                         'android:dataExtractionRules="@xml/data_extraction_exclusions" '
                         'android:roundIcon="@mipmap/ic_launcher">'
                         '<activity android:name=".MainActivity" android:exported="true">'
                         '<intent-filter><action android:name="android.intent.action.MAIN"/>'
                         '<category android:name="android.intent.category.LAUNCHER"/></intent-filter></activity>'
                         + components + '</application></manifest>')


def elf64(align=16384):
    data = bytearray(120)
    data[:6] = b"\x7fELF\x02\x01"
    struct.pack_into("<H", data, 18, 183)
    struct.pack_into("<Q", data, 32, 64)
    struct.pack_into("<HH", data, 54, 56, 1)
    struct.pack_into("<IIQQQQQQ", data, 64, 1, 5, 0, 0, 0, 120, 120, align)
    return bytes(data)


class AuditTest(unittest.TestCase):
    def test_expected_manifest(self):
        _, errors = inspect_manifest(manifest())
        self.assertEqual([], errors)

    def test_sensitive_permission_and_backup(self):
        _, errors = inspect_manifest(manifest(
            extra='<uses-permission android:name="android.permission.READ_CONTACTS"/>', backup="true"))
        self.assertEqual(2, len(errors))

    def test_exported_component_blocked(self):
        _, errors = inspect_manifest(manifest(components='<service android:name="Bad" android:exported="true"/>'))
        self.assertEqual(1, len(errors))

    def test_known_protected_profile_receiver(self):
        _, errors = inspect_manifest(manifest(components=
            '<receiver android:name="androidx.profileinstaller.ProfileInstallReceiver" '
            'android:exported="true" android:permission="android.permission.DUMP"/>'))
        self.assertEqual([], errors)

    def test_elf_alignment_extracted(self):
        self.assertEqual([16384], elf_info(elf64(), "arm64-v8a")["load_alignments"])
        self.assertEqual([4096], elf_info(elf64(4096), "arm64-v8a")["load_alignments"])

    def test_wrong_architecture_and_truncation(self):
        with self.assertRaises(ValueError):
            elf_info(elf64(), "armeabi-v7a")
        with self.assertRaises(ValueError):
            elf_info(elf64()[:64], "arm64-v8a")

    def test_single_abi_package_gate(self):
        with tempfile.TemporaryDirectory() as temp:
            apk = Path(temp) / "fixture.apk"
            with zipfile.ZipFile(apk, "w") as archive:
                archive.writestr("lib/arm64-v8a/libsample.so", elf64())
            _, errors = inspect_native(apk, {"arm64-v8a"}, exact=True)
            self.assertEqual([], errors)
            _, errors = inspect_native(apk, {"armeabi-v7a"}, exact=True)
            self.assertTrue(any("missing" in e for e in errors))
            self.assertTrue(any("Unexpected native ABI" in e for e in errors))

    def test_single_abi_package_rejects_unaligned_64_bit_library(self):
        with tempfile.TemporaryDirectory() as temp:
            apk = Path(temp) / "fixture.apk"
            with zipfile.ZipFile(apk, "w") as archive:
                archive.writestr("lib/arm64-v8a/libsample.so", elf64(4096))
            _, errors = inspect_native(apk, {"arm64-v8a"}, exact=True)
            self.assertTrue(any("not 16KB aligned" in e for e in errors))

    def test_release_rejects_debuggable_and_test_only(self):
        root = manifest()
        root.insert(0, ET.Element("uses-sdk", {"{http://schemas.android.com/apk/res/android}minSdkVersion": "24",
                                              "{http://schemas.android.com/apk/res/android}targetSdkVersion": "35"}))
        app = root.find("application")
        for attr in ("debuggable", "testOnly"):
            app.set("{http://schemas.android.com/apk/res/android}" + attr, "true")
        _, errors = inspect_manifest(root, release=True)
        self.assertEqual(2, len(errors))

    def test_release_requires_expected_sdk_and_accepts_non_debug(self):
        root = manifest()
        _, errors = inspect_manifest(root, release=True)
        self.assertEqual(["Unexpected release SDK levels"], errors)
        root.insert(0, ET.Element("uses-sdk", {"{http://schemas.android.com/apk/res/android}minSdkVersion": "24",
                                              "{http://schemas.android.com/apk/res/android}targetSdkVersion": "35"}))
        _, errors = inspect_manifest(root, release=True)
        self.assertEqual([], errors)

    def test_launcher_icon_required_in_packaged_manifest(self):
        root = manifest()
        app = root.find("application")
        namespace = "{http://schemas.android.com/apk/res/android}"
        app.attrib.pop(namespace + "icon")
        app.set(namespace + "roundIcon", "@null")
        _, errors = inspect_manifest(root)
        self.assertEqual(["Missing launcher icon", "Missing launcher roundIcon"], errors)

    def test_microphone_feature_must_remain_optional(self):
        root = manifest()
        node = root.find("uses-feature")
        node.set("{http://schemas.android.com/apk/res/android}required", "true")
        _, errors = inspect_manifest(root)
        self.assertEqual(["Microphone must be an optional feature"], errors)


    def test_elf_rejects_invalid_load_segment_range(self):
        for filesz, memsz in [(121, 121), (120, 119)]:
            data = bytearray(elf64())
            struct.pack_into("<QQ", data, 64 + 32, filesz, memsz)
            with self.assertRaisesRegex(ValueError, "segment range"):
                elf_info(data, "arm64-v8a")

    def test_elf_rejects_incongruent_load_offset_and_virtual_address(self):
        data = bytearray(elf64())
        struct.pack_into("<Q", data, 64 + 16, 1)
        with self.assertRaisesRegex(ValueError, "congruence"):
            elf_info(data, "arm64-v8a")


    def test_unreviewed_permission_fails_even_outside_denylist(self):
        _, errors = inspect_manifest(manifest(extra=
            '<uses-permission android:name="android.permission.BLUETOOTH_CONNECT"/>'))
        self.assertEqual(["Unreviewed permission: android.permission.BLUETOOTH_CONNECT"], errors)

    def test_internal_receiver_permission_requires_signature_declaration(self):
        name = "com.najim.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
        requested = f'<uses-permission android:name="{name}"/>'
        for level in ("signature", "0x00000002"):
            _, errors = inspect_manifest(manifest(extra=requested +
                f'<permission android:name="{name}" android:protectionLevel="{level}"/>'))
            self.assertEqual([], errors)
        for declaration in ("", f'<permission android:name="{name}" android:protectionLevel="normal"/>'):
            _, errors = inspect_manifest(manifest(extra=requested + declaration))
            self.assertTrue(any("signature" in error for error in errors))

    def test_unknown_custom_permission_is_rejected(self):
        _, errors = inspect_manifest(manifest(extra=
            '<permission android:name="com.najim.android.UNKNOWN" android:protectionLevel="signature"/>'))
        self.assertTrue(any("Unreviewed custom permission" in error for error in errors))

    def test_launcher_deep_link_or_missing_export_rejected(self):
        root = manifest()
        launcher = root.find("application/activity")
        ns = "{http://schemas.android.com/apk/res/android}"
        ET.SubElement(launcher.find("intent-filter"), "data", {ns + "scheme": "najim"})
        _, errors = inspect_manifest(root)
        self.assertIn("Launcher must expose only MAIN/LAUNCHER", errors)
        launcher.find("intent-filter").remove(launcher.find("intent-filter/data"))
        launcher.set(ns + "exported", "false")
        _, errors = inspect_manifest(root)
        self.assertIn("Launcher must expose only MAIN/LAUNCHER", errors)

    def test_duplicate_launcher_and_unprotected_profile_receiver_rejected(self):
        root = manifest(components=
            '<receiver android:name="androidx.profileinstaller.ProfileInstallReceiver" android:exported="true"/>')
        app = root.find("application")
        app.append(ET.fromstring(ET.tostring(app.find("activity"))))
        _, errors = inspect_manifest(root)
        self.assertIn("Expected exactly one MainActivity launcher", errors)
        self.assertTrue(any("Unreviewed exported component" in error for error in errors))

    def test_camera_hardware_must_remain_optional(self):
        root = manifest()
        ns = "{http://schemas.android.com/apk/res/android}"
        for node in root.findall("uses-feature"):
            if node.get(ns + "name") == "android.hardware.camera":
                node.set(ns + "required", "true")
        _, errors = inspect_manifest(root)
        self.assertIn("android.hardware.camera must be optional", errors)

    def test_backup_agent_shared_uid_and_custom_task_affinity_blocked(self):
        root = manifest()
        ns = "{http://schemas.android.com/apk/res/android}"
        root.set(ns + "sharedUserId", "com.najim.shared")
        app = root.find("application")
        app.set(ns + "backupAgent", ".Agent")
        app.set(ns + "taskAffinity", "com.other")
        _, errors = inspect_manifest(root)
        self.assertIn("Shared UID is not permitted", errors)
        self.assertIn("Custom backup agent is not permitted", errors)
        self.assertIn("Unreviewed application task affinity", errors)


    def test_packaged_backup_rule_references_required(self):
        root = manifest()
        app = root.find("application")
        ns = "{http://schemas.android.com/apk/res/android}"
        app.attrib.pop(ns + "fullBackupContent")
        app.set(ns + "dataExtractionRules", "@null")
        _, errors = inspect_manifest(root)
        self.assertIn("Missing explicit backup rule reference: fullBackupContent", errors)
        self.assertIn("Missing explicit backup rule reference: dataExtractionRules", errors)
