#!/usr/bin/env bash
# Exports the CurseForge pack from the pack source and the already-built Mineheim Core jar.
# With CORE_PROJECT_ID and CORE_FILE_ID set, Mineheim Core is a manifest entry on its CurseForge
# project instead of a jar in overrides. Never rebuilds the mods.
set -euo pipefail
cd "$(dirname "$0")/.."

version=$(sed -n 's/^version = "\(.*\)"$/\1/p' pack/pack.toml)
core="build/dist/mineheim-core-$version.jar"
if [ ! -f "$core" ]; then
  echo "Missing $core; run scripts/build.sh first." >&2
  exit 1
fi
if ! command -v packwiz > /dev/null; then
  go install "$(grep -om1 'github.com/packwiz/packwiz@[^ ]*' .github/workflows/ci.yml)"
  PATH="$PATH:$(go env GOPATH)/bin"
fi

stage=build/curseforge-pack
rm -rf "$stage"
mkdir -p build/dist
cp -r pack "$stage"

# CurseForge accepts a jar that is not on CurseForge only when it is on its approved non-CurseForge
# list (https://support.curseforge.com/support/solutions/articles/9000197279-moderation-policies).
# Smoky Firewood is not hosted on CurseForge and not on that list, so the CurseForge pack leaves it out.
rm "$stage/mods/smoky-firewood.pw.toml" "$stage/config/lithium.properties"

if [ -n "${CORE_PROJECT_ID:-}" ] || [ -n "${CORE_FILE_ID:-}" ]; then
  if [ -z "${CORE_PROJECT_ID:-}" ] || [ -z "${CORE_FILE_ID:-}" ]; then
    echo "Set both CORE_PROJECT_ID and CORE_FILE_ID, or neither." >&2
    exit 1
  fi
  if ! [[ "$CORE_PROJECT_ID" =~ ^[0-9]+$ && "$CORE_FILE_ID" =~ ^[0-9]+$ ]]; then
    echo "CORE_PROJECT_ID and CORE_FILE_ID must be numbers." >&2
    exit 1
  fi
  sha512=$(sha512sum "$core" | cut -d' ' -f1)
  cat > "$stage/mods/mineheim-core.pw.toml" <<EOF
name = "Mineheim Core"
filename = "mineheim-core-$version.jar"
side = "both"
pin = true

[download]
hash-format = "sha512"
hash = "$sha512"
mode = "metadata:curseforge"

[update.curseforge]
project-id = $CORE_PROJECT_ID
file-id = $CORE_FILE_ID
EOF
else
  cp "$core" "$stage/mods/"
fi

(
  cd "$stage"
  packwiz refresh
  packwiz curseforge export -o "../dist/Mineheim-$version-curseforge.zip"
)
