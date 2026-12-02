#!/usr/bin/env python3
"""Inspect the built APK, not just the source manifest. Standard library only."""
import json
import pathlib
import struct
import sys
import xml.etree.ElementTree as ET
import zipfile

A = "{http://schemas.android.com/apk/res/android}"
ABI = {"armeabi-v7a": (1, 40), "arm64-v8a": (2, 183),
       "x86": (1, 3), "x86_64": (2, 62)}
REQUIRED = {"armeabi-v7a", "arm64-v8a"}
REQUIRED_PERMISSIONS = {"android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE",
                        "android.permission.CAMERA", "android.permission.RECORD_AUDIO"}
DENIED_PERMISSIONS = {"android.permission.READ_CONTACTS", "android.permission.WRITE_CONTACTS",
    "android.permission.READ_SMS", "android.permission.SEND_SMS", "android.permission.RECEIVE_SMS",
    "android.permission.ACCESS_FINE_LOCATION",
    "android.permission.ACCESS_COARSE_LOCATION", "android.permission.ACCESS_BACKGROUND_LOCATION",
    "android.permission.READ_EXTERNAL_STORAGE", "android.permission.WRITE_EXTERNAL_STORAGE",
    "android.permission.MANAGE_EXTERNAL_STORAGE", "android.permission.REQUEST_INSTALL_PACKAGES",
    "android.permission.SYSTEM_ALERT_WINDOW", "android.permission.READ_PHONE_STATE",
    "android.permission.READ_CALL_LOG", "android.permission.WRITE_CALL_LOG",
    "android.permission.QUERY_ALL_PACKAGES"}
INTERNAL_RECEIVER_PERMISSION = "com.najim.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
ALLOWED_PERMISSIONS = REQUIRED_PERMISSIONS | {INTERNAL_RECEIVER_PERMISSION}
COMPONENTS = {"activity", "activity-alias", "service", "receiver", "provider"}


def inspect_manifest(root, release=False):
    errors = []
    permissions = sorted({node.get(A + "name", "") for node in root
                          if node.tag.startswith("uses-permission")})
    if not REQUIRED_PERMISSIONS.issubset(permissions):
        errors.append("Required app permissions missing")
    for permission in sorted(set(permissions) - ALLOWED_PERMISSIONS):
        prefix = "Unexpected sensitive permission: " if permission in DENIED_PERMISSIONS else "Unreviewed permission: "
        errors.append(prefix + permission)
    declared = root.findall("permission")
    for node in declared:
        if node.get(A + "name") != INTERNAL_RECEIVER_PERMISSION:
            errors.append("Unreviewed custom permission: " + node.get(A + "name", ""))
    internal = [node for node in declared if node.get(A + "name") == INTERNAL_RECEIVER_PERMISSION]
    if internal or INTERNAL_RECEIVER_PERMISSION in permissions:
        # apkanalyzer may render protectionLevel as an enum or its numeric value.
        if (len(internal) != 1 or internal[0].get(A + "protectionLevel") not in
                {"signature", "2", "0x2", "0x00000002"}):
            errors.append("Internal receiver permission must be declared exactly once as signature")
    microphones = [node for node in root.findall("uses-feature")
                   if node.get(A + "name") == "android.hardware.microphone"]
    if len(microphones) != 1 or microphones[0].get(A + "required") != "false":
        errors.append("Microphone must be an optional feature")
    for feature in ("android.hardware.camera", "android.hardware.camera.any"):
        nodes = [node for node in root.findall("uses-feature") if node.get(A + "name") == feature]
        if len(nodes) != 1 or nodes[0].get(A + "required") != "false":
            errors.append(feature + " must be optional")
    if root.get("package") != "com.najim.android":
        errors.append("Unexpected application ID")
    app = root.find("application")
    if app is None:
        raise ValueError("Missing application")
    if app.get(A + "allowBackup") != "false":
        errors.append("Backup must be disabled")
    # APK analyzer may render resource references as symbolic names or numeric IDs.
    # The source rules and their exact paths are checked by test_backup_policy.py.
    for attr in ("fullBackupContent", "dataExtractionRules"):
        value = app.get(A + attr, "")
        if not value.startswith("@") or value in ("@", "@null", "@0x00000000", "@0x0", "@0"):
            errors.append("Missing explicit backup rule reference: " + attr)
    for attribute in ("icon", "roundIcon"):
        if app.get(A + attribute) in (None, "", "@null", "0x0", "@0x00000000"):
            errors.append("Missing launcher " + attribute)
    if release:
        for attribute in ("debuggable", "testOnly"):
            if app.get(A + attribute, "false") != "false":
                errors.append("Release must not enable " + attribute)
        sdk = root.find("uses-sdk")
        if sdk is None or sdk.get(A + "minSdkVersion") != "24" or sdk.get(A + "targetSdkVersion") != "35":
            errors.append("Unexpected release SDK levels")
    if app.get(A + "sharedUserId") is not None or root.get(A + "sharedUserId") is not None:
        errors.append("Shared UID is not permitted")
    if app.get(A + "backupAgent") is not None:
        errors.append("Custom backup agent is not permitted")
    if app.get(A + "taskAffinity") is not None:
        errors.append("Unreviewed application task affinity")
    components = []
    launchers = []
    for item in app:
        if item.tag not in COMPONENTS:
            continue
        name = item.get(A + "name", "")
        exported = item.get(A + "exported")
        permission = item.get(A + "permission", app.get(A + "permission"))
        # Default exported behavior varies by API and component type; require explicit
        # false for providers and for components with intent filters except allowed entries.
        exposed = exported == "true" or (exported is None and
                   (item.tag == "provider" or item.find("intent-filter") is not None))
        components.append({"type": item.tag, "name": name, "exported": exported,
                           "permission": permission, "potentially_exposed": exposed})
        if item.tag == "activity" and name in (".MainActivity", "com.najim.android.MainActivity"):
            launchers.append(item)
            filters = item.findall("intent-filter")
            valid_filter = (len(filters) == 1 and
                            len(filters[0]) == 2 and
                            [node.get(A + "name") for node in filters[0].findall("action")] ==
                            ["android.intent.action.MAIN"] and
                            [node.get(A + "name") for node in filters[0].findall("category")] ==
                            ["android.intent.category.LAUNCHER"])
            if exported != "true" or not valid_filter:
                errors.append("Launcher must expose only MAIN/LAUNCHER")
            if item.get(A + "taskAffinity") is not None:
                errors.append("Unreviewed launcher task affinity")
            continue
        if not exposed:
            continue
        if (item.tag == "receiver" and
                name == "androidx.profileinstaller.ProfileInstallReceiver" and
                exported == "true" and item.get(A + "permission") == "android.permission.DUMP"):
            continue
        errors.append("Unreviewed exported component: " + name)
    if len(launchers) != 1:
        errors.append("Expected exactly one MainActivity launcher")
    return {"permissions": permissions, "components": components,
            "allowBackup": app.get(A + "allowBackup"),
            "usesCleartextTraffic": app.get(A + "usesCleartextTraffic"),
            "debuggable": app.get(A + "debuggable", "false"),
            "testOnly": app.get(A + "testOnly", "false"),
            "icon": app.get(A + "icon"),
            "roundIcon": app.get(A + "roundIcon")}, errors


def elf_info(data, abi):
    if len(data) < 52 or data[:4] != b"\x7fELF" or data[5] != 1:
        raise ValueError("Invalid little-endian ELF")
    elf_class = data[4]
    machine = struct.unpack_from("<H", data, 18)[0]
    if (elf_class, machine) != ABI[abi]:
        raise ValueError("ELF class/machine mismatch")
    if elf_class == 2:
        if len(data) < 64:
            raise ValueError("Truncated ELF64 header")
        phoff = struct.unpack_from("<Q", data, 32)[0]
        entsize, count = struct.unpack_from("<HH", data, 54)
        fmt = "<IIQQQQQQ"
    else:
        phoff = struct.unpack_from("<I", data, 28)[0]
        entsize, count = struct.unpack_from("<HH", data, 42)
        fmt = "<IIIIIIII"
    if not count or entsize < struct.calcsize(fmt) or phoff + entsize * count > len(data):
        raise ValueError("Invalid program header table")
    alignments = []
    for index in range(count):
        fields = struct.unpack_from(fmt, data, phoff + index * entsize)
        if fields[0] != 1:  # PT_LOAD
            continue
        alignment = fields[-1]
        if elf_class == 2:
            _, _, offset, vaddr, _, filesz, memsz, _ = fields
        else:
            _, offset, vaddr, _, filesz, memsz, _, _ = fields
        if filesz > memsz or offset > len(data) or filesz > len(data) - offset:
            raise ValueError("Invalid ELF load segment range")
        if alignment > 1 and (alignment & (alignment - 1) or offset % alignment != vaddr % alignment):
            raise ValueError("Invalid ELF load segment congruence")
        alignments.append(alignment)
    if not alignments:
        raise ValueError("ELF has no load segments")
    return {"class": 32 if elf_class == 1 else 64, "machine": machine,
            "load_alignments": alignments}


def inspect_native(apk, required=REQUIRED, exact=False):
    inventory, errors = [], []
    with zipfile.ZipFile(apk) as archive:
        names = archive.namelist()
        if len(names) != len(set(names)):
            errors.append("Duplicate ZIP entries")
        for item in archive.infolist():
            if not item.filename.startswith("lib/") or not item.filename.endswith(".so"):
                continue
            parts = item.filename.split("/")
            if len(parts) != 3 or parts[1] not in ABI:
                errors.append("Unsupported native library path: " + item.filename)
                continue
            abi = parts[1]
            try:
                if item.file_size > 128 * 1024 * 1024:
                    raise ValueError("Native library exceeds audit size bound")
                info = elf_info(archive.read(item), abi)
                inventory.append({"path": item.filename, "abi": abi, "bytes": item.file_size, **info})
                if abi in ("arm64-v8a", "x86_64") and any(
                        alignment < 16384 or alignment & (alignment - 1)
                        for alignment in info["load_alignments"]):
                    errors.append("64-bit ELF not 16KB aligned: " + item.filename)
            except (ValueError, struct.error) as error:
                errors.append(item.filename + ": " + str(error))
        present = {entry["abi"] for entry in inventory}
        if not required.issubset(present):
            errors.append("Required ARM ABI missing: " + ", ".join(sorted(required - present)))
        if exact and present - required:
            errors.append("Unexpected native ABI in single-ABI APK: " + ", ".join(sorted(present - required)))
    return inventory, errors


def main(apk, manifest, report, expected_abi=None, release=False):
    manifest_info, errors = inspect_manifest(ET.parse(manifest).getroot(), release=release)
    libraries, native_errors = inspect_native(apk, {expected_abi} if expected_abi else REQUIRED,
                                              exact=expected_abi is not None)
    errors.extend(native_errors)
    result = {"manifest": manifest_info, "native_libraries": libraries,
              "errors": errors, "status": "failed" if errors else "passed"}
    report.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print(f"APK audit: {len(manifest_info['permissions'])} permissions, "
          f"{len(libraries)} native libraries; {len(errors)} findings")
    for error in errors:
        print(error)
    return 1 if errors else 0


if __name__ == "__main__":
    import argparse
    parser = argparse.ArgumentParser()
    parser.add_argument("apk", type=pathlib.Path)
    parser.add_argument("manifest", type=pathlib.Path)
    parser.add_argument("report", type=pathlib.Path)
    parser.add_argument("--abi", choices=sorted(REQUIRED))
    parser.add_argument("--release", action="store_true")
    args = parser.parse_args()
    sys.exit(main(args.apk, args.manifest, args.report, args.abi, args.release))
