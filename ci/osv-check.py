#!/usr/bin/env python3
"""Outside audit X9: checks every library in the release build against the OSV database
(osv.dev, which includes GitHub's security advisories). Fails on a HIGH or CRITICAL advisory,
and on one with no severity given (second audit Y17), unless ci/osv-allow.txt names it with a
reason. Prints every advisory it finds.

Usage: osv-check.py app/build/aagaaru-libraries.txt
       osv-check.py app/build/aagaaru-build-tools.txt --report-only
--report-only (second audit Y16, for the build tools, which don't ship in the app): prints every
advisory with its level and never fails.
"""
import json
import re
import sys
import urllib.request

LINE = re.compile(r"[-+\\| ]*--- ([\w.\-]+):([\w.\-]+):?([\w.\-]*)(?: -> ([\w.\-]+))?")
BLOCKING = {"HIGH", "CRITICAL", "UNKNOWN"}


def post(url, body):
    req = urllib.request.Request(url, data=json.dumps(body).encode(), headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.load(r)


def get(url):
    with urllib.request.urlopen(url, timeout=60) as r:
        return json.load(r)


def libraries(path):
    found = {}
    for line in open(path, encoding="utf-8"):
        m = LINE.search(line)
        if not m:
            continue
        group, artifact, version, resolved = m.groups()
        version = resolved or version
        if version and not version.startswith("{"):
            found[f"{group}:{artifact}"] = version
    return found


def allowed():
    try:
        rows = open("ci/osv-allow.txt", encoding="utf-8").read().splitlines()
    except FileNotFoundError:
        return set()
    return {r.split()[0] for r in rows if r.strip() and not r.startswith("#")}


def severity(vuln):
    level = (vuln.get("database_specific") or {}).get("severity")
    if level:
        return level.upper().replace("MODERATE", "MEDIUM")
    return "UNKNOWN"


def main():
    report_only = "--report-only" in sys.argv[2:]
    libs = libraries(sys.argv[1])
    tag = "OSV_TOOLS" if report_only else "OSV"
    print(f"{tag}_LIBRARIES {len(libs)}")
    if not libs:
        print("No libraries found in the list; the list format changed?")
        return 0 if report_only else 1
    names = sorted(libs)
    queries = [{"package": {"ecosystem": "Maven", "name": n}, "version": libs[n]} for n in names]
    results = []
    try:
        for i in range(0, len(queries), 500):
            results += post("https://api.osv.dev/v1/querybatch", {"queries": queries[i:i + 500]})["results"]
    except Exception as e:  # report-only never stops the build over the network
        if not report_only:
            raise
        print(f"{tag}_SKIPPED osv.dev could not be reached: {e}")
        return 0
    allow = allowed()
    blocking = []
    for name, res in zip(names, results):
        for v in res.get("vulns", []):
            full = get(f"https://api.osv.dev/v1/vulns/{v['id']}")
            level = severity(full)
            ids = {full["id"], *full.get("aliases", [])}
            note = "allowed" if ids & allow else ""
            print(f"{tag}_FINDING {level} {full['id']} {name}:{libs[name]} {note}".rstrip())
            if level in BLOCKING and not ids & allow:
                blocking.append(f"{full['id']} in {name}:{libs[name]}")
    if report_only:
        print(f"{tag}_REPORTED {len(blocking)} high, critical or unrated (report only, nothing ships from here)")
        return 0
    if blocking:
        print("OSV_BLOCKING " + "; ".join(blocking))
        return 1
    print("OSV_OK no HIGH, CRITICAL or unrated advisories")
    return 0


if __name__ == "__main__":
    sys.exit(main())
