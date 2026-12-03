#!/usr/bin/env python3
"""Local read-only field preflight; never installs, launches or approves an APK."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess

NAME = re.compile(r"Najim-(full|lite)-(arm32|arm64)-(debug|release)\.apk")
SHA = re.compile(r"[0-9a-fA-F]{64}")
ABI = {"arm32": "armeabi-v7a", "arm64": "arm64-v8a"}


def candidate(path, expected):
    match = NAME.fullmatch(path.name)
    if not match or not SHA.fullmatch(expected):
        raise ValueError("Expected named Debug or owner-signed Release candidate and SHA-256")
    digest = hashlib.sha256()
    with path.open("rb") as source:
        for block in iter(lambda: source.read(1024 * 1024), b""):
            digest.update(block)
    if digest.hexdigest() != expected.lower():
        raise ValueError("APK SHA-256 mismatch")
    edition, arch, mode = match.groups()
    return {"edition": edition, "architecture": arch, "mode": mode,
            "apk_sha256": digest.hexdigest()}


def device_info(sdk, abilist, page, arch):
    if not re.fullmatch(r"[0-9]{1,3}", sdk) or int(sdk) < 24:
        raise ValueError("Unsupported or unverified Android SDK")
    abis = abilist.split(",")
    if (not abilist or any(not re.fullmatch(r"[A-Za-z0-9_-]{1,32}", x) for x in abis)
            or len(abis) != len(set(abis)) or ABI[arch] not in abis):
        raise ValueError("Selected APK ABI not verified on device")
    if page not in ("4096", "16384"):
        raise ValueError("Unknown or unsupported device page size")
    return {"sdk": int(sdk), "required_abi": ABI[arch], "page_size": int(page)}


DEVICE_QUERY = "getprop ro.build.version.sdk && getprop ro.product.cpu.abilist && getconf PAGE_SIZE"


# Only the primary Android user and a single monolithic installed APK are supported.
# The remote command is fixed; no host-supplied path or credential enters the shell.
INSTALLED_QUERY = DEVICE_QUERY + (
    ' && { p=$(pm path --user 0 com.najim.android) || exit 1; '
    'case "$p" in package:/data/app/*/base.apk) ;; *) exit 1;; esac; '
    'case "$p" in *[!a-zA-Z0-9_./=+~:-]*) exit 1;; esac; '
    'sha256sum < "${p#package:}"; }'
)


def adb_read(installed=False):
    try:
        result = subprocess.run(["adb", "shell", "-T", INSTALLED_QUERY if installed else DEVICE_QUERY], capture_output=True,
                                text=True, timeout=15, check=True)
    except (OSError, subprocess.SubprocessError, UnicodeError):
        raise ValueError("ADB unavailable, unauthorized, ambiguous or timed out") from None
    return result.stdout


def preflight(path, expected, read=None, *, installed=False):
    apk = candidate(path, expected)
    # One shell transport prevents evidence being combined from different devices
    # if the connected device changes between separate ADB commands.
    fields = (read() if read is not None else adb_read(installed)).splitlines()
    if len(fields) != (4 if installed else 3):
        raise ValueError("Incomplete or unexpected device metadata")
    device = device_info(*fields[:3], apk["architecture"])
    result = {"status": "preflight-only", "field_acceptance": "pending",
              "apk": apk, "device": device}
    if installed:
        match = re.fullmatch(r"([0-9a-fA-F]{64})[ \t]+-", fields[3])
        if not match or match.group(1).lower() != apk["apk_sha256"]:
            raise ValueError("Installed APK digest not verified or differs from candidate")
        result["installed_apk"] = {"user": 0, "package": "com.najim.android",
                                   "sha256": apk["apk_sha256"], "matches": True}
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--sha256", required=True, help="Trusted APK digest from approved run/signing report")
    parser.add_argument("--installed", action="store_true", help="Also check the installed base APK for Android user 0")
    args = parser.parse_args()
    try:
        print(json.dumps(preflight(args.apk, args.sha256, installed=args.installed), indent=2))
    except (OSError, ValueError) as error:
        parser.exit(1, "Field preflight failed: " + (str(error) if isinstance(error, ValueError) else "Cannot read APK") + "\n")


if __name__ == "__main__":
    main()
