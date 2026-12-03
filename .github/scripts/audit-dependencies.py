#!/usr/bin/env python3
"""CI only: query public Maven coordinates; never send source, secrets or user data."""
import hashlib
import json
import pathlib
import re
import sys
import time
import urllib.error
import urllib.request

URL = "https://api.osv.dev/v1/querybatch"
MAX_RESPONSE = 4 * 1024 * 1024
MAX_PAGES = 10
COORDINATE = re.compile(r"[A-Za-z0-9_.-]+:[A-Za-z0-9_.-]+")
VERSION = re.compile(r"[A-Za-z0-9_.+-]{1,128}")
ADVISORY = re.compile(r"[A-Za-z0-9_.:-]{1,256}")


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        raise ValueError("Unexpected OSV redirect")


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError("Duplicate OSV JSON key")
        result[key] = value
    return result


def parse_batch(data, count):
    if len(data) > MAX_RESPONSE:
        raise ValueError("OSV response too large")
    obj = json.loads(data, object_pairs_hook=unique_object)
    if not isinstance(obj, dict) or set(obj) != {"results"}:
        raise ValueError("Unexpected OSV response envelope")
    results = obj["results"]
    if not isinstance(results, list) or len(results) != count:
        raise ValueError("OSV returned an incomplete batch")
    return results


def query(queries):
    request = urllib.request.Request(
        URL, data=json.dumps({"queries": queries}).encode("utf-8"),
        headers={"Content-Type": "application/json"}, method="POST")
    opener = urllib.request.build_opener(NoRedirect())
    for attempt in range(3):
        try:
            with opener.open(request, timeout=30) as response:
                if response.status != 200 or response.geturl() != URL:
                    raise ValueError("Unexpected OSV response origin/status")
                return parse_batch(response.read(MAX_RESPONSE + 1), len(queries))
        except urllib.error.HTTPError as error:
            if error.code != 429 and not 500 <= error.code <= 599:
                raise
        except (urllib.error.URLError, TimeoutError):
            pass
        if attempt < 2:
            time.sleep(5 * (attempt + 1))
    raise RuntimeError("OSV unavailable after bounded retries")


def read_components(path):
    rows = [tuple(line.split("\t")) for line in
            path.read_text(encoding="utf-8").splitlines()]
    if not rows or any(len(row) != 2 or not COORDINATE.fullmatch(row[0]) or
                       not VERSION.fullmatch(row[1]) or
                       row[1].endswith("+") or row[1].upper().endswith("-SNAPSHOT")
                       for row in rows):
        raise ValueError("Invalid dependency inventory")
    if len(set(rows)) != len(rows):
        raise ValueError("Duplicate dependency inventory row")
    return sorted(rows)


def parse_result(result):
    # An empty object is a valid no-match OSV querybatch result. Error-shaped
    # or malformed objects must never be interpreted as no vulnerabilities.
    if not isinstance(result, dict) or set(result) - {"vulns", "next_page_token"}:
        raise ValueError("Invalid OSV result")
    vulns = result.get("vulns", [])
    token = result.get("next_page_token", "")
    if not isinstance(vulns, list) or not isinstance(token, str) or len(token) > 4096:
        raise ValueError("Invalid OSV findings or page token")
    ids = []
    for item in vulns:
        if not isinstance(item, dict) or not isinstance(item.get("id"), str) or not ADVISORY.fullmatch(item["id"]):
            raise ValueError("Invalid OSV advisory ID")
        ids.append(item["id"])
    return ids, token


def scan(components, query_batch=query):
    findings = set()
    seen_pages = set()
    for offset in range(0, len(components), 50):
        pending = [{"package": {"ecosystem": "Maven", "name": name}, "version": version}
                   for name, version in components[offset:offset + 50]]
        for _ in range(MAX_PAGES):
            if not pending:
                break
            results = query_batch(pending)
            if not isinstance(results, list) or len(results) != len(pending):
                raise ValueError("OSV returned an incomplete batch")
            next_page = []
            for item, result in zip(pending, results):
                name, version = item["package"]["name"], item["version"]
                ids, token = parse_result(result)
                findings.update((name, version, advisory) for advisory in ids)
                if token:
                    page = (name, version, token)
                    if page in seen_pages:
                        raise ValueError("Repeated OSV page token")
                    seen_pages.add(page)
                    next_page.append(dict(item, page_token=token))
            pending = next_page
        if pending:
            raise RuntimeError("OSV pagination limit exceeded")
    return findings


def audit(path):
    report_path = path.parent / "osv-results.json"
    # Never leave a previous successful report as evidence after a failed scan.
    report_path.write_text(json.dumps({"status": "incomplete"}) + "\n", encoding="utf-8")
    inventory_digest = hashlib.sha256(path.read_bytes()).hexdigest()
    scopes_path = path.parent / "scopes.tsv"
    scopes_digest = hashlib.sha256(scopes_path.read_bytes()).hexdigest() if scopes_path.exists() else None
    components = read_components(path)
    findings = scan(components)
    if hashlib.sha256(path.read_bytes()).hexdigest() != inventory_digest or (
            scopes_digest is not None and hashlib.sha256(scopes_path.read_bytes()).hexdigest() != scopes_digest):
        raise ValueError("Dependency inventory changed during scan")
    report = {"inventory_sha256": inventory_digest, "scopes_sha256": scopes_digest,
              "status": "findings" if findings else "no-known-findings",
              "components_checked": len(components),
              "findings": [{"package": p, "version": v, "id": i}
                           for p, v, i in sorted(findings)]}
    report_path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(f"OSV checked {len(components)} resolved Maven components; {len(findings)} matches")
    for package, version, advisory in sorted(findings):
        print(f"{package}:{version} — {advisory}")
    return 1 if findings else 0


if __name__ == "__main__":
    try:
        sys.exit(audit(pathlib.Path(sys.argv[1])))
    except (OSError, ValueError, KeyError, TypeError, RuntimeError) as error:
        print(f"Dependency audit incomplete: {error}", file=sys.stderr)
        sys.exit(2)
