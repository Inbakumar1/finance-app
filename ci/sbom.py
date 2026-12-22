#!/usr/bin/env python3
"""Second audit Y19: writes a CycloneDX 1.5 bill of materials (JSON) from the list of libraries in
the release build (the output of `gradlew :app:dependencies --configuration releaseRuntimeClasspath`).

Usage: sbom.py app/build/aagaaru-libraries.txt app/build/aagaaru-sbom.cdx.json
"""
import json
import re
import sys
import uuid
from datetime import datetime, timezone

LINE = re.compile(r"[-+\\| ]*--- ([\w.\-]+):([\w.\-]+):?([\w.\-]*)(?: -> ([\w.\-]+))?")


def libraries(path):
    found = {}
    for line in open(path, encoding="utf-8"):
        m = LINE.search(line)
        if not m:
            continue
        group, artifact, version, resolved = m.groups()
        version = resolved or version
        if version and not version.startswith("{"):
            found[(group, artifact)] = version
    return found


def app_version():
    text = open("app/build.gradle.kts", encoding="utf-8").read()
    m = re.search(r'versionName = "([^"]+)"', text)
    return m.group(1) if m else "unknown"


def main():
    libs = libraries(sys.argv[1])
    if not libs:
        print("No libraries found; the list format changed?")
        return 1
    components = [
        {
            "type": "library",
            "group": g,
            "name": a,
            "version": v,
            "purl": f"pkg:maven/{g}/{a}@{v}",
            "bom-ref": f"pkg:maven/{g}/{a}@{v}",
        }
        for (g, a), v in sorted(libs.items())
    ]
    bom = {
        "bomFormat": "CycloneDX",
        "specVersion": "1.5",
        "serialNumber": "urn:uuid:" + str(uuid.uuid4()),
        "version": 1,
        "metadata": {
            "timestamp": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
            "component": {"type": "application", "name": "Aagaaru", "version": app_version()},
            "tools": [{"name": "ci/sbom.py"}],
        },
        "components": components,
    }
    with open(sys.argv[2], "w", encoding="utf-8") as f:
        json.dump(bom, f, indent=1)
    print(f"SBOM_COMPONENTS {len(components)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
