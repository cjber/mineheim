#!/usr/bin/env bash
# Plays a scripted session of the built pack on its own muted Xvfb display and saves the README and
# store screenshots to docs/screenshots/ and the store header to media/header.png. Builds the pack
# first if build/dist/ has none, so run scripts/build.sh yourself after changing the pack.
#
# Fabric API comes from the capture project itself.
set -euo pipefail
cd "$(dirname "$0")/.."

version=$(sed -n 's/^version = "\(.*\)"$/\1/p' pack/pack.toml)
pack="build/dist/Mineheim-$version.mrpack"
[ -f "$pack" ] || scripts/build.sh

rm -rf capture/build/pack-client
python3 -I scripts/install.py "$pack" capture/build/pack-client --side client \
  --skip mods/fabric-api-

# A random start far above :1 keeps sessions from racing for one display; -displayfd can return the user's :1.
(
  cd capture
  xvfb-run -n "$((400 + RANDOM % 400))" -a -s "-screen 0 1920x1080x24 -nolisten tcp" \
    env SDL_AUDIODRIVER=dummy ALSOFT_DRIVERS=null ./gradlew --no-daemon --console=plain runClientGameTest
)
# A film run leaves its frames for scripts/film.sh to encode, and a playtest its fights in
# capture/build/run/clientGameTest/playtest/.
[ -z "${CAPTURE_FILM:-}${CAPTURE_PLAYTEST:-}" ] || exit 0

mkdir -p docs/screenshots
cp capture/build/run/clientGameTest/screenshots/mineheim-*.png docs/screenshots/
# The run directory is wiped each run, so a frame here is this run's (CAPTURE_ONLY may skip it).
if [ -f capture/build/run/clientGameTest/screenshots/header.png ]; then
  python3 -I scripts/header.py
fi
ls -l docs/screenshots
