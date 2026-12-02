#!/usr/bin/env python3
"""Measure the four actual APK files and enforce edition/ABI/build-specific size ceilings."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import sys
import zipfile

MIB = 1024 * 1024
# Initial guardrails, not measured optimization targets. Based on the previous
# successful uncompressed artifact ZIP sizes, rounded upward with headroom.
BUDGET_MIB = {
    "debug": {"full-arm32": 33, "full-arm64": 40, "lite-arm32": 23, "lite-arm64": 25},
    "release": {"full-arm32": 28, "full-arm64": 35, "lite-arm32": 18, "lite-arm64": 20},
}
SUFFIX = {"debug": "debug", "release": "release-unsigned"}


def category(name):
    if re.fullmatch(r"classes(?:[2-9][0-9]*|1[0-9]+)?\.dex", name):
        return "dex"
    if name.startswith("lib/"):
        return "native"
    if name.startswith("assets/"):
        return "assets"
    if name.startswith("res/") or name == "resources.arsc":
        return "resources"
    if name.startswith("META-INF/"):
        return "metadata"
    return "other"


def measure(apk, ceiling):
    size = apk.stat().st_size
    errors = []
    if not 0 < size <= ceiling:
        errors.append(f"APK size {size} exceeds budget {ceiling} or is empty")
    # Reject large files before reading contents; metadata is useful for diagnosis
    # but do not parse an arbitrarily large archive.
    result = {"apk_bytes": size, "budget_bytes": ceiling, "errors": errors}
    if errors:
        return result
    digest = hashlib.sha256()
    with apk.open("rb") as source:
        for block in iter(lambda: source.read(1024 * 1024), b""):
            digest.update(block)
    totals = {key: {"entries": 0, "compressed_bytes": 0, "uncompressed_bytes": 0}
              for key in ("dex", "native", "assets", "resources", "metadata", "other")}
    try:
        with zipfile.ZipFile(apk) as archive:
            names = set()
            for entry in archive.infolist():
                if entry.filename in names:
                    errors.append("Duplicate ZIP entry")
                names.add(entry.filename)
                if entry.is_dir():
                    continue
                part = totals[category(entry.filename)]
                part["entries"] += 1
                part["compressed_bytes"] += entry.compress_size
                part["uncompressed_bytes"] += entry.file_size
            if not {"AndroidManifest.xml", "classes.dex"}.issubset(names):
                errors.append("Missing APK manifest or primary DEX")
            if not totals["native"]["entries"]:
                errors.append("Missing native payload")
    except (OSError, zipfile.BadZipFile, ValueError) as error:
        errors.append("Invalid ZIP: " + str(error))
    compressed = sum(part["compressed_bytes"] for part in totals.values())
    overhead = size - compressed
    if overhead < 0:
        errors.append("ZIP compressed payload exceeds file length")
    result.update(sha256=digest.hexdigest(), categories=totals,
                  compressed_payload_bytes=compressed,
                  zip_and_signing_overhead_bytes=overhead)
    return result


def audit(directory, mode):
    budgets = BUDGET_MIB[mode]
    expected = {f"Najim-{variant}-{SUFFIX[mode]}.apk": variant for variant in budgets}
    actual = {p.name for p in directory.glob("*.apk") if p.is_file()}
    errors = ["Missing APK: " + name for name in sorted(expected.keys() - actual)]
    errors += ["Unexpected APK: " + name for name in sorted(actual - expected.keys())]
    variants = {}
    for name, variant in expected.items():
        if name not in actual:
            continue
        info = measure(directory / name, budgets[variant] * MIB)
        variants[variant] = info
        errors.extend(variant + ": " + error for error in info["errors"])
    return {"schema": 1, "mode": mode, "variants": variants,
            "errors": errors, "status": "failed" if errors else "passed"}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("directory", type=Path)
    parser.add_argument("mode", choices=sorted(BUDGET_MIB))
    parser.add_argument("report", type=Path)
    args = parser.parse_args()
    result = audit(args.directory, args.mode)
    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    for variant, info in result["variants"].items():
        print(f"{variant}: {info['apk_bytes']} bytes / {info['budget_bytes']} bytes")
    for error in result["errors"]:
        print(error, file=sys.stderr)
    return 1 if result["errors"] else 0


if __name__ == "__main__":
    sys.exit(main())
