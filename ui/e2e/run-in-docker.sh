#!/usr/bin/env bash
# Runs the e2e tests without starting the application on this machine. This machine builds the UI (`ng build` into
# e2e-dist) and the server's classes with the jars they need (target/e2e), and runs `playwright test`. Three
# containers run the rest and share one network namespace:
#   - mongo: MongoDB, with database e2e_i of worker i; it holds the namespace and its published ports;
#   - server: E2eWorkers in a JRE, one server per Playwright worker on ports 8101 and up, each serving the build;
#   - browser: the browser server of the official Playwright image in the tests' version, as linux/arm64 on every
#     machine (an x86 one emulates it): the screenshots are taken where they are compared. It runs from the
#     playwright-core of node_modules, mounted read-only, so the container downloads nothing.
# Only the ports of the servers, through which the tests reset their data, and a free port of the browser server
# are published, on 127.0.0.1. The browser reaches the servers on the loopback of the namespace, at the same
# addresses as the tests here.
# The containers are removed when the script ends, also on a failure or Ctrl+C; each carries the label
# jobs-crawler-e2e=<name of the run>, so leftovers of a killed run are found with
# `docker ps -a --filter label=jobs-crawler-e2e`.
# Arguments go to `playwright test`, e.g. `npm run e2e:docker -- review.e2e.ts --update-snapshots=changed`.
#
# `ui/e2e/run-in-docker.sh --images` starts nothing: it prints the images a run would use, one per line as
# `<image> <platform>`, `-` for a platform the run does not set (the machine's own). The warm-up of the CI runners
# reads it, so the call and the format change only together with it. It needs node, but no node_modules, Docker or
# network. If the version of Playwright cannot be read from package-lock.json, it prints nothing to stdout, gives
# the reason on stderr and exits non-zero.
set -euo pipefail
cd "$(dirname "$0")/.."
ui="$PWD"
root="$(dirname "$ui")"

# The lock file, not node_modules: --images works before `npm ci`.
version="$(node -e '
const version = require("./package-lock.json").packages?.["node_modules/@playwright/test"]?.version;
if (!version) {
    console.error("ui/package-lock.json has no version of @playwright/test");
    process.exit(1);
}
process.stdout.write(version);
')"
# The tags of docker-compose.yml and of the Dockerfile's runtime stage.
mongo_image=mongo:8
server_image=eclipse-temurin:25-jre-alpine
browser_image="mcr.microsoft.com/playwright:v$version-noble"
browser_platform=linux/arm64
if [ "${1:-}" = --images ]; then
    printf '%s %s\n' "$mongo_image" - "$server_image" - "$browser_image" "$browser_platform"
    exit 0
fi

core="$(dirname "$(node -p "require.resolve('playwright-core/package.json')")")"
export E2E_WORKERS="${E2E_WORKERS:-$([ -n "${CI:-}" ] && echo 2 || echo 4)}"
workers="$E2E_WORKERS"
# E2eWorkers.FIRST_PORT and FIRST_PORT of playwright.config.ts; the servers start one after another.
first_port=8101
last_port=$((first_port + workers - 1))
# E2E_RUN_ID names the run where something else must find its containers (CI's cleanup step); without it the run
# gets a name of its own, so two runs on one Docker never touch each other's containers.
run="jobs-crawler-e2e-${E2E_RUN_ID:-$$-$RANDOM}"
label="jobs-crawler-e2e=$run"
# Limits from docker stats of a whole run, with a margin, so an e2e run cannot take the memory that other
# containers of the same Docker need: a browser per worker, the servers of all workers in one JVM.
browser_memory="$((700 * workers + 400))m"
server_memory=1g
mongo_memory=512m

cleanup() {
    local status=$?
    trap - EXIT INT TERM
    if [ -d e2e-results ] && docker container inspect "$run-server" >/dev/null 2>&1; then
        docker logs "$run-server" >e2e-results/server.log 2>&1 || true
    fi
    # The two that share the namespace of mongo go first.
    for container in "$run-browser" "$run-server" "$run-mongo"; do
        docker rm -f -v "$container" >/dev/null 2>&1 || true
    done
    exit "$status"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

fail_with_logs() {
    echo "$1" >&2
    for container in "$run-server" "$run-browser" "$run-mongo"; do
        echo "Log of $container:" >&2
        docker logs "$container" >&2 || true
    done
    exit 1
}

running() {
    [ "$(docker inspect -f '{{.State.Running}}' "$1" 2>/dev/null)" = true ]
}

# A pull on a slow network takes a large part of the run, so the run says which image it has to fetch.
for image in "$mongo_image" "$server_image" "$browser_image"; do
    if ! docker image inspect "$image" >/dev/null 2>&1; then
        echo "Image $image is not on this machine; docker pulls it." >&2
    fi
done

# Started first, so MongoDB and the browser come up while this machine builds; --rm takes the anonymous volumes of
# mongo along. The cache of MongoDB is capped: the test data is small, the memory of CI is not.
docker run -d --rm --name "$run-mongo" --label "$label" --memory "$mongo_memory" \
    -p "127.0.0.1:$first_port-$last_port:$first_port-$last_port" -p 127.0.0.1::3000 \
    "$mongo_image" --wiredTigerCacheSizeGB 0.25 >/dev/null
docker run -d --init --name "$run-browser" --label "$label" --memory "$browser_memory" \
    --network "container:$run-mongo" --platform "$browser_platform" -v "$core:/opt/playwright-core:ro" \
    --user pwuser --workdir /home/pwuser "$browser_image" \
    node /opt/playwright-core/cli.js run-server --port 3000 --host 0.0.0.0 >/dev/null
browser_port="$(docker port "$run-mongo" 3000/tcp | head -1)"
browser_port="${browser_port##*:}"

npx ng build --configuration development --output-path e2e-dist
# The jars are copied into target/e2e, so the container needs no path outside the repository.
(cd "$root" && rm -rf target/e2e &&
    mvn -q -B -ntp test-compile dependency:copy-dependencies dependency:build-classpath -DincludeScope=test \
        -Dmdep.prependGroupId=true -DoutputDirectory=target/e2e/lib -Dmdep.prefix=target/e2e/lib \
        -Dmdep.outputFile=target/e2e/classpath)

# The repository is mounted read-only at its own path: the class path and the folder of the build stay valid.
# -XX:TieredStopAtLevel=1 is what `mvn spring-boot:test-run` adds for a quick start; the heap leaves room for the
# rest of the JVM within the limit. The time zone is that of CI.
docker run -d --name "$run-server" --label "$label" --memory "$server_memory" --network "container:$run-mongo" \
    -e TZ=UTC -v "$root:$root:ro" --workdir "$root" "$server_image" \
    java -XX:TieredStopAtLevel=1 -XX:MaxRAMPercentage=60 \
    -cp "target/test-classes:target/classes:$(cat "$root/target/e2e/classpath")" \
    io.github.akolpako.jobscrawler.E2eWorkers "$workers" ui/e2e-dist/browser mongodb://127.0.0.1:27017 >/dev/null

ready=false
for _ in $(seq 420); do
    if curl -s -o /dev/null "http://127.0.0.1:$browser_port/" &&
        curl -sf -o /dev/null "http://127.0.0.1:$last_port/api/settings"; then
        ready=true
        break
    fi
    for container in "$run-mongo" "$run-browser" "$run-server"; do
        if ! running "$container"; then
            fail_with_logs "Container $container stopped."
        fi
    done
    sleep 1
done
if [ "$ready" != true ]; then
    fail_with_logs "The browser server or the servers on ports $first_port-$last_port did not answer within 420 s."
fi

E2E_BROWSER_WS="ws://127.0.0.1:$browser_port/" npx playwright test "$@"
