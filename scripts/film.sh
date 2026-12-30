#!/usr/bin/env bash
# Films a short trailer of the pack: views of the world between first-person play with the HUD. The
# capture gametest renders each shot frame by frame at 24 fps (CAPTURE_FILM,
# capture/src/gametest/java/dev/cjber/mineheim/capture/Film.java), each shot is encoded to
# build/film/<shot>.mp4, and the cut crossfades them in order under a title card into
# build/film/mineheim.mp4. The Film workflow renders the shots in parallel on CI.
#
#   scripts/film.sh             every shot, then the cut
#   scripts/film.sh list        the shots in cut order, as JSON
#   scripts/film.sh shoot SHOT  one shot, upright for a phone when it is named SHOT-tall, with a list of
#                               the sounds played in it in build/film/<shot>.csv
#   scripts/film.sh cut         the cut, from the shots in build/film/
set -euo pipefail
cd "$(dirname "$0")/.."

shots=(fjord sail dig stones fight hall feast brew farewell)
out=build/film
fade=1

shoot() {
  CAPTURE_FILM=$1 scripts/capture.sh
  mkdir -p "$out"
  local frames="capture/build/run/clientGameTest/film/${1%-tall}"
  ffmpeg -y -loglevel error -framerate 24 -i "$frames/%04d.png" \
    -c:v libx264 -preset slow -crf 14 -pix_fmt yuv420p "$out/$1.mp4"
  cp "$frames/sounds.csv" "$out/$1.csv"
}

duration() {
  ffprobe -v error -show_entries format=duration -of csv=p=0 "$out/$1.mp4"
}

cut() {
  python3 -I scripts/header.py --card "$out/card.png"
  local inputs=() filter="" last="0:v" offset=0 i
  for i in "${!shots[@]}"; do
    inputs+=(-i "$out/${shots[$i]}.mp4")
    if [ "$i" -gt 0 ]; then
      offset=$(awk -v o="$offset" -v d="$(duration "${shots[$((i - 1))]}")" -v f="$fade" \
        'BEGIN { print o + d - f }')
      filter+="[$last][$i:v]xfade=transition=fade:duration=$fade:offset=${offset}[x$i];"
      last="x$i"
    fi
  done
  local total
  total=$(awk -v o="$offset" -v d="$(duration "${shots[-1]}")" 'BEGIN { print o + d }')
  # The title fades in over the first shot and out before the second, and the film fades in from
  # black and out to it.
  filter+="[${#shots[@]}:v]format=rgba,fade=t=in:st=1:d=1:alpha=1,fade=t=out:st=5:d=1:alpha=1[card];"
  filter+="[$last][card]overlay=eof_action=pass,fade=t=in:d=1,"
  filter+="fade=t=out:st=$(awk -v t="$total" 'BEGIN { print t - 1.5 }'):d=1.5,format=yuv420p[film]"
  ffmpeg -y -loglevel error "${inputs[@]}" -loop 1 -framerate 24 -t 6 -i "$out/card.png" \
    -filter_complex "$filter" -map "[film]" -c:v libx264 -preset slow -crf 18 -movflags +faststart \
    "$out/mineheim.mp4"
  echo "wrote $out/mineheim.mp4 ($total s)"
}

case "${1:-}" in
  list) printf '%s\n' "${shots[@]}" | python3 -c 'import json, sys; print(json.dumps(sys.stdin.read().split()))' ;;
  shoot) shoot "$2" ;;
  cut) cut ;;
  "")
    for shot in "${shots[@]}"; do shoot "$shot"; done
    cut
    ;;
  *) echo "usage: $0 [list | shoot SHOT | cut]" >&2; exit 2 ;;
esac
