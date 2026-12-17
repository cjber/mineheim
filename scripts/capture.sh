#!/usr/bin/env bash
# Plays a scripted session of the built pack on its own muted Xvfb display and saves the README and
# store screenshots to docs/screenshots/. Builds the pack first if build/dist/ has none, so run
# scripts/build.sh yourself after changing the pack.
#
# Fabric API comes from the capture project itself. Sodium is left out because its terrain renderer
# throws when the client gametest renders a screenshot; it changes performance, not how the game looks.
set -euo pipefail
cd "$(dirname "$0")/.."

version=$(sed -n 's/^version = "\(.*\)"$/\1/p' pack/pack.toml)
pack="build/dist/Mineheim-$version.mrpack"
[ -f "$pack" ] || scripts/build.sh

rm -rf capture/build/pack-client
python3 -I scripts/install.py "$pack" capture/build/pack-client --side client \
  --skip mods/fabric-api- --skip mods/sodium-

(
  cd capture
  SDL_AUDIODRIVER=dummy ALSOFT_DRIVERS=null \
    xvfb-run -a -s "-screen 0 1920x1080x24" \
    ./gradlew --no-daemon --console=plain runClientGameTest
)

mkdir -p docs/screenshots
cp capture/build/run/clientGameTest/screenshots/mineheim-*.png docs/screenshots/
ls -l docs/screenshots
