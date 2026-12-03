#!/usr/bin/env bash
# Runs the e2e tests with Chromium in the official Playwright image, so the screenshots match on every machine and
# in CI. The tests, the server and the UI dev server stay on this machine; the browser reaches them through the
# Playwright connection. Arguments go to `playwright test`, e.g. `npm run e2e:docker -- --update-snapshots`.
set -euo pipefail
cd "$(dirname "$0")/.."

version="$(node -p "require('@playwright/test/package.json').version")"
port="${E2E_BROWSER_PORT:-3731}"
name="jobs-crawler-e2e-browser-$$"

# The platform of CI, emulated on an Apple chip: the baselines are taken where they are compared.
docker run -d --init --name "$name" --platform linux/amd64 -p "127.0.0.1:$port:3000" \
    --user pwuser --workdir /home/pwuser "mcr.microsoft.com/playwright:v$version-noble" \
    /bin/sh -c "npx -y playwright@$version run-server --port 3000 --host 0.0.0.0" >/dev/null
trap 'docker rm -f "$name" >/dev/null' EXIT

for _ in $(seq 120); do
    curl -s -o /dev/null "http://127.0.0.1:$port/" && break
    if [ "$(docker inspect -f '{{.State.Running}}' "$name")" != true ]; then
        docker logs "$name" >&2
        exit 1
    fi
    sleep 1
done

E2E_BROWSER_WS="ws://127.0.0.1:$port/" npx playwright test "$@"
