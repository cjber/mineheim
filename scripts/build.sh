#!/usr/bin/env bash
# Builds the nine Mineheim mods that are not yet on the stores (No Ore Through Portals from mod/,
# Mineheim Mead from mead/, Mineheim Portals from portals/, Mineheim Smithy from smithy/, Mineheim
# Wilds from wilds/, Mineheim Islands from islands/, Mineheim Fixes from fixes/, and Hearth & Comfort and Regional Resources for Minecraft 26.1.2 from their
# repositories), adds them to a copy of the pack, and exports the Modrinth pack and the CurseForge
# pack into build/dist/.
set -euo pipefail
cd "$(dirname "$0")/.."

# The Hearth & Comfort commit that builds for Minecraft 26.1.2.
hearth_ref=6cae06729617a4c562829b982e15bec5abf8356a

version=$(sed -n 's/^version = "\(.*\)"$/\1/p' pack/pack.toml)
if ! command -v packwiz > /dev/null; then
  go install "$(grep -om1 'github.com/packwiz/packwiz@[^ ]*' .github/workflows/ci.yml)"
  PATH="$PATH:$(go env GOPATH)/bin"
fi
rm -rf build/local-mods build/pack build/dist
mkdir -p build/local-mods build/dist

(cd mod && ./gradlew --no-daemon --console=plain build)
cp mod/build/libs/no-ore-through-portals-*.jar build/local-mods/

(cd mead && ./gradlew --no-daemon --console=plain build)
cp mead/build/libs/mineheim-mead-*.jar build/local-mods/

(cd portals && ./gradlew --no-daemon --console=plain build)
cp portals/build/libs/mineheim-portals-*.jar build/local-mods/

(cd smithy && ./gradlew --no-daemon --console=plain build)
cp smithy/build/libs/mineheim-smithy-*.jar build/local-mods/

(cd wilds && ./gradlew --no-daemon --console=plain build)
cp wilds/build/libs/mineheim-wilds-*.jar build/local-mods/

scripts/regional-source.sh
cp build/regional-resources/build/libs/regional-resources-*.jar build/local-mods/

(cd islands && ./gradlew --no-daemon --console=plain build)
cp islands/build/libs/mineheim-islands-*.jar build/local-mods/

(cd fixes && ./gradlew --no-daemon --console=plain build)
cp fixes/build/libs/mineheim-fixes-*.jar build/local-mods/

if [ ! -d build/hearth-and-comfort ]; then
  git clone --quiet https://github.com/cjber/hearth-and-comfort.git build/hearth-and-comfort
fi
git -C build/hearth-and-comfort fetch --quiet origin "$hearth_ref"
git -C build/hearth-and-comfort -c advice.detachedHead=false checkout --quiet "$hearth_ref"
(cd build/hearth-and-comfort && ./gradlew --no-daemon --console=plain -Pminecraft_version=26.1.2 build)
cp build/hearth-and-comfort/build/libs/hearth-and-comfort-*+26.1.2.jar build/local-mods/

cp -r pack build/pack
cp build/local-mods/*.jar build/pack/mods/
cd build/pack
packwiz refresh
packwiz modrinth export -o "../dist/Mineheim-$version.mrpack"

# CurseForge accepts a jar that is not on CurseForge only when it is on its approved non-CurseForge
# list (https://support.curseforge.com/support/solutions/articles/9000197279-moderation-policies).
# Smoky Firewood is on Modrinth only and not on that list, so the CurseForge pack leaves it out.
rm mods/smoky-firewood.pw.toml config/lithium.properties
packwiz refresh
packwiz curseforge export -o "../dist/Mineheim-$version-curseforge.zip"
ls -l ../dist
