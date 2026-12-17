"""Installs a MineHeim .mrpack into a directory for one side, as a launcher or server host would.

Downloads every file the side needs, checks each against its SHA-512 from the pack index, and copies
the pack's overrides. Usage: install.py PACK.mrpack DEST --side server|client [--skip PREFIX ...]
"""

import argparse
import hashlib
import json
import pathlib
import urllib.request
import zipfile

parser = argparse.ArgumentParser()
parser.add_argument("mrpack", type=pathlib.Path)
parser.add_argument("dest", type=pathlib.Path)
parser.add_argument("--side", choices=["client", "server"], required=True)
parser.add_argument(
    "--skip",
    action="append",
    default=[],
    help="leave out files whose path starts with this, such as mods the environment already provides",
)
args = parser.parse_args()

with zipfile.ZipFile(args.mrpack) as pack:
    index = json.loads(pack.read("modrinth.index.json"))
    for entry in index["files"]:
        if entry.get("env", {}).get(args.side, "required") == "unsupported":
            continue
        if any(entry["path"].startswith(prefix) for prefix in args.skip):
            continue
        target = args.dest / entry["path"]
        target.parent.mkdir(parents=True, exist_ok=True)
        request = urllib.request.Request(entry["downloads"][0], headers={"User-Agent": "mineheim-install"})
        data = urllib.request.urlopen(request).read()
        if hashlib.sha512(data).hexdigest() != entry["hashes"]["sha512"]:
            raise SystemExit(f"{entry['path']}: SHA-512 does not match the pack index")
        target.write_bytes(data)
    for folder in ("overrides/", f"{args.side}-overrides/"):
        for name in pack.namelist():
            if not name.startswith(folder) or name.endswith("/"):
                continue
            relative = name[len(folder):]
            if any(relative.startswith(prefix) for prefix in args.skip):
                continue
            target = args.dest / relative
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(pack.read(name))

print(f"Installed {index['name']} {index['versionId']} ({args.side}) into {args.dest}")
