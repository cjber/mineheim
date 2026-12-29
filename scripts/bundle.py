"""Bundle the Mineheim mods into one Fabric jar with nested jars.

Usage: python3 -I scripts/bundle.py VERSION OUTPUT JAR...
"""

import json
import sys
import zipfile
from pathlib import Path

# Every mod the jar must hold, so a build that loses one fails here.
MOD_IDS = {
    "mineheim_fixes",
    "mineheim_islands",
    "mineheim_mead",
    "mineheim_portals",
    "mineheim_smithy",
    "mineheim_wilds",
    "noportalore",
    "regionalresources",
}


def fail(message):
    print(f"bundle.py: error: {message}", file=sys.stderr)
    sys.exit(1)


def read_mod(jar):
    try:
        with zipfile.ZipFile(jar) as archive:
            try:
                raw = archive.read("fabric.mod.json")
            except KeyError:
                fail(f"{jar} has no fabric.mod.json")
    except zipfile.BadZipFile:
        fail(f"{jar} is not a valid jar")
    try:
        data = json.loads(raw)
    except (UnicodeDecodeError, json.JSONDecodeError) as error:
        fail(f"{jar} has an invalid fabric.mod.json: {error}")
    mod_id = data.get("id") if isinstance(data, dict) else None
    if not isinstance(mod_id, str) or not mod_id:
        fail(f"{jar} has no mod id in fabric.mod.json")
    return mod_id, data["version"]


def entry(name, data):
    info = zipfile.ZipInfo(name, date_time=(1980, 1, 1, 0, 0, 0))
    info.compress_type = zipfile.ZIP_DEFLATED
    info.create_system = 3
    info.external_attr = 0o100644 << 16
    return info, data


def main():
    if len(sys.argv) < 4:
        print("usage: bundle.py VERSION OUTPUT JAR...", file=sys.stderr)
        return 2
    version, output = sys.argv[1], Path(sys.argv[2])
    jars = [Path(arg) for arg in sys.argv[3:]]
    root = Path(__file__).resolve().parent.parent

    mod_ids = {}
    versions = {}
    nested_names = set()
    nested = []
    for jar in sorted(jars, key=lambda path: path.name):
        if not jar.is_file():
            fail(f"missing jar: {jar}")
        if jar.name.endswith("-sources.jar"):
            fail(f"{jar} is a sources jar")
        mod_id, mod_version = read_mod(jar)
        if mod_id in mod_ids:
            fail(f"{jar} and {mod_ids[mod_id]} both have mod id {mod_id}")
        mod_ids[mod_id] = jar
        versions[mod_id] = mod_version
        if jar.name in nested_names:
            fail(f"two jars are named {jar.name}")
        nested_names.add(jar.name)
        nested.append((jar.name, jar.read_bytes()))
    if set(mod_ids) != MOD_IDS:
        fail(f"expected {sorted(MOD_IDS)}, got {sorted(mod_ids)}")

    try:
        metadata = json.loads((root / "core" / "fabric.mod.json").read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as error:
        fail(f"could not read core/fabric.mod.json: {error}")
    metadata["version"] = version
    # Fabric prefers a jar in the mods folder to a nested one, so an old copy left there would win.
    metadata["breaks"] = {mod_id: f"<{versions[mod_id]}" for mod_id in sorted(versions)}
    metadata["jars"] = [{"file": f"META-INF/jars/{name}"} for name, _ in nested]

    files = [
        ("LICENSE", (root / "LICENSE").read_bytes()),
        ("assets/mineheim_core/icon.png", (root / "media" / "icon-400.png").read_bytes()),
        ("fabric.mod.json", (json.dumps(metadata, indent=2, ensure_ascii=False) + "\n").encode("utf-8")),
    ]
    files.extend((f"META-INF/jars/{name}", data) for name, data in nested)

    output.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(output, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
        for name, data in sorted(files):
            info, body = entry(name, data)
            archive.writestr(info, body)


if __name__ == "__main__":
    sys.exit(main())
