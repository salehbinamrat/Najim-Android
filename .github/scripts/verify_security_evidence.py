#!/usr/bin/env python3
"""Verify exact scope coverage and bind a successful OSV report to its inputs."""
import hashlib
import json
from pathlib import Path
import re
import sys

VARIANTS = ("fullArm32", "fullArm64", "liteArm32", "liteArm64")
REQUIRED = {"rootBuildscript"} | {
    variant + mode + suffix
    for variant in VARIANTS
    for mode in ("Debug", "Release")
    for suffix in ("RuntimeClasspath", "UnitTestRuntimeClasspath")
}
ALLOWED = REQUIRED | {"appBuildscript"}
COORDINATE = re.compile(r"[A-Za-z0-9_.-]+:[A-Za-z0-9_.-]+")
VERSION = re.compile(r"[A-Za-z0-9_.+-]{1,128}")


def read_rows(data, width):
    rows = [tuple(line.split("\t")) for line in data.decode("utf-8").splitlines()]
    if not rows or any(len(row) != width for row in rows) or len(set(rows)) != len(rows):
        raise ValueError("Missing, malformed or duplicate inventory rows")
    for row in rows:
        name, version = row[-2:]
        if (not COORDINATE.fullmatch(name) or not VERSION.fullmatch(version)
                or version.endswith("+") or version.upper().endswith("-SNAPSHOT")):
            raise ValueError("Invalid dependency identity")
    return set(rows)


def verify(directory):
    inventory = (directory / "components.tsv").read_bytes()
    scopes = (directory / "scopes.tsv").read_bytes()
    components = read_rows(inventory, 2)
    scoped = read_rows(scopes, 3)
    names = {row[0] for row in scoped}
    if not REQUIRED <= names or not names <= ALLOWED:
        raise ValueError("Missing or unknown dependency scope")
    if {row[1:] for row in scoped} != components:
        raise ValueError("Scope union differs from scanned inventory")
    report = json.loads((directory / "osv-results.json").read_text(encoding="utf-8"))
    if not isinstance(report, dict) or report.get("status") != "no-known-findings" or report.get("findings") != []:
        raise ValueError("OSV report not clean and complete")
    if type(report.get("components_checked")) is not int or report["components_checked"] != len(components):
        raise ValueError("OSV component count mismatch")
    for key, data in (("inventory_sha256", inventory), ("scopes_sha256", scopes)):
        if report.get(key) != hashlib.sha256(data).hexdigest():
            raise ValueError("OSV evidence digest mismatch: " + key)
    return {"status": "passed", "components": len(components), "scope_count": len(names),
            "inventory_sha256": report["inventory_sha256"], "scopes_sha256": report["scopes_sha256"]}


def main(directory):
    output = directory / "security-evidence.json"
    output.write_text('{"status":"incomplete"}\n', encoding="utf-8")
    result = verify(directory)
    output.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print(f"Security evidence verified: {result['components']} components, {result['scope_count']} scopes")


if __name__ == "__main__":
    try:
        main(Path(sys.argv[1]))
    except (OSError, ValueError, TypeError, KeyError) as error:
        print("Security evidence incomplete: " + str(error), file=sys.stderr)
        sys.exit(1)
