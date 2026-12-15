#!/usr/bin/env bash
# Takes the pictures of the README again into docs/images: the GIFs of a day with the app and of the onboarding, in the
# light and the dark theme, and the screenshots of four screens in both themes. Run it after a change of the look.
#
# It builds the UI, starts the server of the e2e tests on a port of its own (made-up data, embedded MongoDB, no
# connection leaves the machine), walks the screens with ui/readme/tour.mjs and stops the server. Chromium is the one
# of this machine (`cd ui && npx playwright install chromium`); ffmpeg makes the GIFs (`brew install ffmpeg`).
#
#   scripts/readme-images.sh              all the pictures of the README
#   scripts/readme-images.sh tour         one scene: tour, onboarding or screens
#   README_PORT=8192 scripts/readme-images.sh
set -euo pipefail
cd "$(dirname "$0")/.."

port="${README_PORT:-8191}"
work="target/readme-images"
out="docs/images"
server="http://127.0.0.1:$port"

command -v ffmpeg >/dev/null || { echo "ffmpeg is not installed" >&2; exit 1; }
if lsof -tiTCP:"$port" -sTCP:LISTEN >/dev/null; then
    echo "Port $port is taken: set README_PORT to a free one" >&2
    exit 1
fi

rm -rf "$work"
mkdir -p "$work" "$out"
(cd ui && npx ng build --configuration development --output-path "../$work/ui" >/dev/null)

mvn -q spring-boot:test-run -Dspring-boot.run.main-class=io.github.akolpako.jobscrawler.E2eServer \
    -Dspring-boot.run.arguments="--server.port=$port --jobs.preset=presets/example --e2e.database=readme --spring.web.resources.static-locations=file:$PWD/$work/ui/browser/" \
    >"$work/server.log" 2>&1 &
maven=$!
# Maven starts the server as a child: stopped by the port it listens on, then Maven itself.
trap 'kill $(lsof -tiTCP:"$port" -sTCP:LISTEN) "$maven" 2>/dev/null || true' EXIT

ready=false
for _ in $(seq 210); do
    if curl -q -s -o /dev/null -f "$server/api/settings"; then
        ready=true
        break
    fi
    if ! kill -0 "$maven" 2>/dev/null; then
        break
    fi
    sleep 2
done
if [ "$ready" != true ]; then
    echo "The server did not answer on port $port. The end of its log:" >&2
    tail -n 40 "$work/server.log" >&2
    exit 1
fi

for theme in light dark; do
    (cd ui && node readme/tour.mjs "$server" "../$work/frames" "$theme" "$@")
done

find "$work/frames" -maxdepth 1 -name '*.png' -exec cp {} "$out/" \;

# One palette per film, taken from what changes between its frames; each frame stays as long as its page did.
for list in "$work"/frames/*/*.ffconcat; do
    [ -e "$list" ] || continue # only `screens` was asked for: no film
    name="$(basename "$(dirname "$list")")"
    ffmpeg -loglevel error -y -f concat -safe 0 -i "$list" \
        -vf "split[a][b];[a]palettegen=max_colors=160:stats_mode=diff[p];[b][p]paletteuse=dither=bayer:bayer_scale=5:diff_mode=rectangle" \
        -fps_mode vfr -loop 0 "$out/$name.gif"
done

ls -l "$out"
