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

# Xvfb picks a free display itself (-displayfd): xvfb-run -a only sees lock files, and an Xvfb from
# another session can hold a display without one in this /tmp.
display_file=$(mktemp)
Xvfb -displayfd 3 -screen 0 1920x1080x24 -nolisten tcp 3>"$display_file" &
xvfb=$!
trap 'kill "$xvfb" 2>/dev/null; rm -f "$display_file"' EXIT
until [ -s "$display_file" ]; do
  kill -0 "$xvfb" || { echo "Xvfb did not start" >&2; exit 1; }
  sleep 0.2
done

(
  cd capture
  DISPLAY=":$(head -n1 "$display_file")" SDL_AUDIODRIVER=dummy ALSOFT_DRIVERS=null \
    ./gradlew --no-daemon --console=plain runClientGameTest
)
# A film run leaves its frames for scripts/film.sh to encode.
[ -z "${CAPTURE_FILM:-}" ] || exit 0

mkdir -p docs/screenshots
cp capture/build/run/clientGameTest/screenshots/mineheim-*.png docs/screenshots/
# The run directory is wiped each run, so a frame here is this run's (CAPTURE_ONLY may skip it).
if [ -f capture/build/run/clientGameTest/screenshots/header.png ]; then
  python3 -I scripts/header.py
fi
ls -l docs/screenshots
