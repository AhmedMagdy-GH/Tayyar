from argparse import ArgumentParser
from hashlib import sha256
import json
from pathlib import Path, PurePosixPath
import urllib.request
from zipfile import ZipFile


def coordinates(jar, cache):
    with ZipFile(jar) as archive:
        entries = {
            PurePosixPath(name).name: sha256(archive.read(name)).digest()
            for name in archive.namelist()
            if name.startswith("BOOT-INF/lib/") and name.endswith(".jar")
        }

    found = {}
    for candidate in cache.rglob("*.jar"):
        name = candidate.name
        if name not in entries:
            continue
        path = candidate.relative_to(cache).parts
        if len(path) < 4 or sha256(candidate.read_bytes()).digest() != entries[name]:
            continue
        group = ".".join(path[:-3])
        artifact, version = path[-3:-1]
        found.setdefault(name, set()).add((group, artifact, version))

    matches = [next(iter(result)) for result in found.values() if len(result) == 1]
    unknown = sorted(name for name in entries if len(found.get(name, ())) != 1)
    return sorted(matches), unknown


def main():
    parser = ArgumentParser(description="Read-only OSV lookup for Spring Boot packaged runtime dependencies")
    parser.add_argument("jar", type=Path)
    parser.add_argument("--maven-cache", type=Path, default=Path.home() / ".m2" / "repository")
    parser.add_argument("--inventory-only", action="store_true")
    args = parser.parse_args()
    matches, unknown = coordinates(args.jar, args.maven_cache)
    queries = [
        {"package": {"name": f"{group}:{artifact}", "ecosystem": "Maven"}, "version": version}
        for group, artifact, version in matches
    ]
    summary = {"jar": args.jar.name, "coordinates": queries, "unmapped": unknown}
    if not args.inventory_only:
        request = urllib.request.Request(
            "https://api.osv.dev/v1/querybatch",
            data=json.dumps({"queries": queries}).encode(),
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        with urllib.request.urlopen(request, timeout=25) as response:
            results = json.load(response)["results"]
        if len(results) != len(queries):
            raise RuntimeError("OSV result count differs from inventory count")
        if any(result.get("next_page_token") for result in results):
            raise RuntimeError("OSV returned additional pages that require verification")
        summary["matches"] = [
            {"coordinate": coordinate, "advisories": [item["id"] for item in result["vulns"]]}
            for coordinate, result in zip(queries, results)
            if result.get("vulns")
        ]
    print(json.dumps(summary, indent=2))


if __name__ == "__main__":
    main()

