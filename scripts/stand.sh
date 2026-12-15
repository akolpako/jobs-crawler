#!/usr/bin/env bash
# The test stand: the server and the UI of the end-to-end tests on invented data (docs/development.md, "Test stand").
#
#   stand.sh start                    checks the ports, starts both in the background, waits until they answer
#   stand.sh reset [--filter-batch]   loads the test data; with the flag also the downloaded batch for the filter
#   stand.sh stop                     stops what listens on the stand's two ports and checks they are free
#
# The logs are in target/stand.
set -euo pipefail
cd "$(dirname "$0")/.."

# The UI reaches the server through ui/e2e/proxy.conf.json, which names the same server port.
server_port=8091
ui_port=4300
server=http://127.0.0.1:$server_port
page=http://localhost:$ui_port
logs=target/stand
# Generous: a first start downloads the dependencies and the embedded MongoDB.
start_seconds=600
stop_seconds=30
curl=(/usr/bin/curl -fsS --noproxy '*')
started=()

usage() {
    echo "usage: scripts/stand.sh start | reset [--filter-batch] | stop" >&2
    exit 2
}

fail() {
    echo "stand.sh: $*" >&2
    exit 1
}

listeners() {
    lsof -nP -iTCP:"$1" -sTCP:LISTEN || true
}

# Says who holds a taken port and fails if one of the two is taken.
ports_free() {
    local port holders free=0
    for port in "$server_port" "$ui_port"; do
        holders=$(listeners "$port")
        if [[ -n "$holders" ]]; then
            printf 'port %s is taken by:\n%s\n' "$port" "$holders" >&2
            free=1
        fi
    done
    return "$free"
}

kill_tree() {
    local child
    for child in $(pgrep -P "$1" || true); do
        kill_tree "$child"
    done
    kill "$1" 2>/dev/null || true
}

# A start that fails or is interrupted leaves nothing running.
kill_started() {
    local pid
    for pid in ${started[@]+"${started[@]}"}; do
        kill_tree "$pid"
    done
}

# wait_for <name> <pid> <url> <log>
wait_for() {
    local deadline=$((SECONDS + start_seconds))
    until "${curl[@]}" -o /dev/null "$3" 2>/dev/null; do
        if ! kill -0 "$2" 2>/dev/null; then
            tail -n 40 "$4" >&2
            fail "the $1 stopped during the start, log: $4"
        fi
        ((SECONDS < deadline)) || fail "the $1 did not answer within $start_seconds s, log: $4"
        sleep 1
    done
}

start() {
    ports_free || fail "nothing was started or stopped"
    [[ -d ui/node_modules ]] || npm --prefix ui ci
    mkdir -p "$logs"
    trap kill_started EXIT
    trap 'exit 130' INT TERM

    nohup mvn -q -ntp spring-boot:test-run \
        -Dspring-boot.run.main-class=io.github.akolpako.jobscrawler.E2eServer \
        -Dspring-boot.run.arguments="--server.port=$server_port --jobs.preset=presets/example" \
        </dev/null >"$logs/server.log" 2>&1 &
    local server_pid=$!
    started+=("$server_pid")
    (cd ui && NG_CLI_ANALYTICS=false exec nohup npx ng serve --port "$ui_port" --proxy-config e2e/proxy.conf.json) \
        </dev/null >"$logs/ui.log" 2>&1 &
    local ui_pid=$!
    started+=("$ui_pid")

    wait_for server "$server_pid" "$server/api/settings" "$logs/server.log"
    wait_for UI "$ui_pid" "$page" "$logs/ui.log"
    trap - EXIT INT TERM
    echo "The stand is up: $page"
}

# reset [--filter-batch]
reset() {
    "${curl[@]}" -X POST "$server/e2e/reset" || fail "the test data was not loaded, is the stand up?"
    echo "test data loaded"
    if [[ "${1:-}" == --filter-batch ]]; then
        "${curl[@]}" -X POST "$server/e2e/filter-batch" || fail "the batch for the filter was not loaded"
        echo "batch for the filter loaded"
    fi
    echo "$page"
}

stop() {
    local port pids
    for port in "$server_port" "$ui_port"; do
        pids=$(lsof -tiTCP:"$port" -sTCP:LISTEN || true)
        if [[ -n "$pids" ]]; then
            printf 'stopping what listens on port %s:\n%s\n' "$port" "$(listeners "$port")"
            # shellcheck disable=SC2086 # one word per process id
            kill $pids
        fi
    done
    local deadline=$((SECONDS + stop_seconds))
    until ports_free 2>/dev/null; do
        if ((SECONDS >= deadline)); then
            ports_free || fail "not stopped within $stop_seconds s"
        fi
        sleep 1
    done
    echo "ports $server_port and $ui_port are free"
}

case "$*" in
    start) start ;;
    reset) reset ;;
    "reset --filter-batch") reset --filter-batch ;;
    stop) stop ;;
    *) usage ;;
esac
