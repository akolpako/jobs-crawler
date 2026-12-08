#!/usr/bin/env bash
# Runs the e2e tests with Chromium in the official Playwright image, so the screenshots match on every machine and
# in CI. The tests, the server and the UI dev server stay on this machine; the browser reaches them through the
# Playwright connection. The browser server runs from the playwright-core of node_modules, mounted read-only, so the
# container downloads nothing and the server matches the tests' version. When it does not answer in time the script
# prints the container's log and fails instead of running the tests. Arguments go to `playwright test`, e.g.
# `npm run e2e:docker -- --update-snapshots`.
set -euo pipefail
cd "$(dirname "$0")/.."

version="$(node -p "require('@playwright/test/package.json').version")"
port="${E2E_BROWSER_PORT:-3731}"
name="jobs-crawler-e2e-browser-$$"
core="$(dirname "$(node -p "require.resolve('playwright-core/package.json')")")"

# The platform of CI, emulated on an Apple chip: the baselines are taken where they are compared.
docker run -d --init --name "$name" --platform linux/amd64 -p "127.0.0.1:$port:3000" \
    -v "$core:/opt/playwright-core:ro" --user pwuser --workdir /home/pwuser "mcr.microsoft.com/playwright:v$version-noble" \
    node /opt/playwright-core/cli.js run-server --port 3000 --host 0.0.0.0 >/dev/null
trap 'docker rm -f "$name" >/dev/null' EXIT

ready=false
for _ in $(seq 120); do
    if curl -s -o /dev/null "http://127.0.0.1:$port/"; then
        ready=true
        break
    fi
    if [ "$(docker inspect -f '{{.State.Running}}' "$name")" != true ]; then
        docker logs "$name" >&2
        exit 1
    fi
    sleep 1
done
if [ "$ready" != true ]; then
    echo "The browser server in container $name did not answer on port $port within 120 s. Its log:" >&2
    docker logs "$name" >&2
    exit 1
fi

E2E_BROWSER_WS="ws://127.0.0.1:$port/" npx playwright test "$@"
