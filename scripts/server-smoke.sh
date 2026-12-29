#!/usr/bin/env bash
# Installs the server side of a built .mrpack into build/server, starts a dedicated server, waits until
# the world is ready, checks that every mod nested in Mineheim Core loaded, stops it, and fails if it
# did not start, did not load them or did not stop cleanly.
set -euo pipefail
cd "$(dirname "$0")/.."
mrpack=${1:?usage: scripts/server-smoke.sh build/dist/Mineheim-VERSION.mrpack}
dir=build/server

rm -rf "$dir"
python3 -I scripts/install.py "$mrpack" "$dir" --side server
python3 -I scripts/check-ship-recipes.py "$dir/mods"
curl -fsSL -o "$dir/server.jar" https://meta.fabricmc.net/v2/versions/loader/26.1.2/0.20.1/1.1.2/server/jar
echo "eula=true" > "$dir/eula.txt"
printf 'online-mode=false\nlevel-seed=mineheim\nspawn-protection=0\n' > "$dir/server.properties"

mkfifo "$dir/console"
exec 3<>"$dir/console"
(cd "$dir" && exec java -Xmx4G -jar server.jar nogui) <&3 > "$dir/server.log" 2>&1 &
pid=$!

deadline=$((SECONDS + 600))
until grep -q 'Done (' "$dir/server.log"; do
  if ! kill -0 "$pid" 2>/dev/null || [ "$SECONDS" -ge "$deadline" ]; then
    tail -n 80 "$dir/server.log"
    kill "$pid" 2>/dev/null || true
    echo "The server did not finish starting." >&2
    exit 1
  fi
  sleep 2
done

grep -E 'Loading [0-9]+ mods' "$dir/server.log"
echo stop >&3
status=0
wait "$pid" || status=$?
exec 3>&-
if [ "$status" -ne 0 ]; then
  tail -n 80 "$dir/server.log"
  echo "The server exited with status $status." >&2
  exit 1
fi
python3 -I - "$dir/mods" "$dir/server.log" <<'PY'
import io
import json
import re
import sys
import zipfile
from pathlib import Path

mods, log_path = Path(sys.argv[1]), Path(sys.argv[2])
core, = mods.glob("mineheim-core-*.jar")
with zipfile.ZipFile(core) as outer:
    nested_ids = []
    for name in sorted(outer.namelist()):
        if not (name.startswith("META-INF/jars/") and name.endswith(".jar")):
            continue
        with zipfile.ZipFile(io.BytesIO(outer.read(name))) as jar:
            nested_ids.append(json.loads(jar.read("fabric.mod.json"))["id"])
if not nested_ids:
    sys.exit(f"{core} has no nested mods")

loaded = set()
in_mods = False
for line in log_path.read_text(encoding="utf-8", errors="replace").splitlines():
    if not in_mods:
        if re.search(r"Loading \d+ mods", line):
            in_mods = True
        continue
    match = re.match(r"^\s*(?:\[[^\]]*\]\s*:?\s*)*(?:-\s+|(?:[|\\]\s*)+--\s+)(\S+)", line)
    if match:
        loaded.add(match.group(1))
    elif loaded:
        break
missing = [mod_id for mod_id in nested_ids if mod_id not in loaded]
if missing:
    sys.exit(f"The server did not load nested mods: {', '.join(missing)}")
print(f"All {len(nested_ids)} nested mods loaded: {', '.join(nested_ids)}")
PY
echo "The server started and stopped cleanly."
