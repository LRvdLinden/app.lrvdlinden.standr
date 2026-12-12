#!/bin/bash
# App-previews Standr: de echte schermen (v2) na elkaar, met een schuifovergang zoals tussen tabbladen. 30 fps, H.264, stille stereo-audio.
set -e
V2=/home/claude/appstore-src/v2
OUT=/home/claude/AppStore/previews/nl-NL
mkdir -p "$OUT"
NAMES="01_overzicht 02_insights 03_invullen 04_voorschot 05_per_maand 06_tarieven"
make() { # dev w h out
  dev=$1; W=$2; H=$3; out=$4
  args=(); i=0
  for n in $NAMES; do args+=(-loop 1 -t 4 -i "$V2/$dev-$n-screen.png"); done
  f=""
  for k in 0 1 2 3 4 5; do f+="[$k:v]scale=$W:-2:flags=lanczos,crop=$W:$H,setsar=1,fps=30,format=yuv420p[v$k];"; done
  prev=v0; off=3.5
  for k in 1 2 3 4 5; do
    t=$([ $((k%2)) = 1 ] && echo slideleft || echo slideleft)
    f+="[$prev][v$k]xfade=transition=$t:duration=0.5:offset=$off[x$k];"; prev=x$k
    off=$(python3 -c "print($off+3.5)")
  done
  ffmpeg -y -loglevel error "${args[@]}" -f lavfi -i anullsrc=channel_layout=stereo:sample_rate=44100 \
    -filter_complex "${f%;}" -map "[$prev]" -map 6:a -c:v libx264 -preset veryfast -crf 18 -profile:v high -level 4.0 \
    -pix_fmt yuv420p -r 30 -c:a aac -b:a 256k -shortest -movflags +faststart "$out"
  ffmpeg -y -loglevel error -i "$V2/$dev-01_overzicht-screen.png" -vf "scale=$W:-2:flags=lanczos,crop=$W:$H" "${out%.mp4}_poster.png"
}
make iphone-6.3 886 1920 "$OUT/iphone_886x1920.mp4"
make ipad-13 1200 1600 "$OUT/ipad_1200x1600.mp4"
