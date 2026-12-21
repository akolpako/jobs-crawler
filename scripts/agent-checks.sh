#!/usr/bin/env bash
# Fast checks for a Claude Code session, wired in .claude/settings.json.
#
#   agent-checks.sh start   UserPromptSubmit: remembers HEAD, so commits made during the turn are checked too,
#                           and the files already changed, so only what the turn changes is checked.
#   agent-checks.sh stop    Stop: compiles with Error Prone and NullAway, runs PMD and ESLint on what the turn
#                           changed, gitleaks and the check of contacts on the changed files; a failure goes back
#                           to the agent (exit 2) instead of ending the turn.
#
# A turn that made a commit runs the tests too: mvn -o verify instead of the compile when the server changed,
# ng test when the UI changed. A turn without a commit does not run them, so it ends as fast as before.
# A session of Agent Orchestrator (AO_SESSION_ID) never runs them here: its worker runs the tests before the push,
# and CI runs them all on the pull request.
set -uo pipefail

mode="${1:?usage: agent-checks.sh start|stop}"
input="$(cat)"
session="$(jq -r '.session_id // "default"' <<<"$input")"

cd "${CLAUDE_PROJECT_DIR:-$(git rev-parse --show-toplevel)}" || exit 0
state_dir="$(git rev-parse --git-dir)/agent-checks"
base_file="$state_dir/$session"
max_lines=120

dirty_files() {
    {
        git diff --name-only "$1"
        git ls-files --others --exclude-standard
    } | sort -u
}

# One line per file: path and content hash, or "-" for a deleted file.
fingerprints() {
    local file
    while read -r file; do
        [[ -n "$file" ]] || continue
        if [[ -f "$file" ]]; then
            printf '%s %s\n' "$file" "$(git hash-object -- "$file")"
        else
            printf '%s -\n' "$file"
        fi
    done
}

# Uncommitted changes from earlier turns are fingerprinted too, so a turn that does not touch them
# does not check them again.
start() {
    mkdir -p "$state_dir"
    local head
    head="$(git rev-parse HEAD)"
    echo "$head" >"$base_file"
    dirty_files "$head" | fingerprints >"$base_file.files"
}

changed_files() {
    local base known=/dev/null
    base="$(cat "$base_file" 2>/dev/null || git rev-parse HEAD)"
    [[ -f "$base_file.files" ]] && known="$base_file.files"
    dirty_files "$base" | fingerprints | grep -vxFf "$known" | sed 's/ [^ ]*$//'
}

# Files of the commits made during the turn; empty when HEAD did not move.
committed_files() {
    local base head
    base="$(cat "$base_file" 2>/dev/null)" || return 0
    head="$(git rev-parse HEAD)"
    [[ -n "$base" && "$base" != "$head" ]] || return 0
    git diff --name-only "$base" "$head"
}

# Resources and docs under src/ do not change what compiles or what PMD reports.
java_changed() {
    grep -qE '^(src/.*\.java$|pom\.xml$|config/pmd/|\.mvn/)' <<<"$1"
}

# Resources count here: a test may read them.
server_changed() {
    grep -qE '^(src/|pom\.xml$|config/pmd/|\.mvn/)' <<<"$1"
}

ui_changed() {
    grep -qE '^ui/(src/|package(-lock)?\.json$|angular\.json$|tsconfig)' <<<"$1"
}

ui_lint_files() {
    local file
    grep -E '^ui/src/.*\.(ts|html)$' <<<"$1" | grep -v '^ui/src/app/api/generated/' | while read -r file; do
        [[ -f "$file" ]] && echo "${file#ui/}"
    done
}

# Runs Maven with the given goals and keeps the error lines.
run_maven() {
    # Not -q: it hides the "PMD Failure: <class>:<line> Rule:<rule>" lines, which are the useful part.
    local output status
    output="$(mvn -B "$@" 2>&1)"
    status=$?
    # Lines without a level after "[ERROR] Failures:" or "Errors:" carry the assertion message of a test.
    awk '/^\[ERROR\] (Failures|Errors): *$/ { block = 1 } /^\[(INFO|WARNING)\]/ { block = 0 }
         /^\[ERROR\]|PMD Failure/ || (block && !/^\[/) { print }' <<<"$output" \
        | grep -vE 'Help 1|re-run Maven|Re-run Maven|For more information|^\[ERROR\] *$'
    return "$status"
}

run_ui() {
    # ng lint lints the whole project; ESLint with the same config takes only the changed files.
    (cd ui && xargs npx --no-install eslint --max-warnings 0) <<<"$1" 2>&1
}

api_contract_changed() {
    grep -qE '^(api/openapi\.yaml$|ui/src/app/api/generated/)' <<<"$1"
}

# The generated UI types must match api/openapi.yaml.
run_api_check() {
    (cd ui && npm run --silent api:check) 2>&1
}

run_ui_tests() {
    (cd ui && NO_COLOR=1 FORCE_COLOR=0 npx --no-install ng test --watch=false) 2>&1
}

run_gitleaks() {
    # One file at a time: gitleaks dir takes a single path. Without gitleaks installed the check is CI's alone.
    command -v gitleaks >/dev/null || return 0
    local file status=0
    while read -r file; do
        [[ -f "$file" ]] || continue
        gitleaks dir --config .gitleaks.toml --no-banner --no-color --redact --verbose --log-level error "$file" 2>&1 || status=1
    done <<<"$1"
    return "$status"
}

# E-mail addresses outside example.com, example.org and example.net, and phone numbers (+41 xx xxx xx xx,
# 0xx xxx xx xx and the international format) in the changed text files: the repository is public.
# Binary files, the lock file of npm and the place data of GeoNames and CLDR are left out.
run_contacts() {
    local file status=0
    while read -r file; do
        [[ -f "$file" ]] || continue
        case "$file" in
            *package-lock.json | ui/public/places/* | src/main/resources/places/*) continue ;;
        esac
        grep -Iq . "$file" 2>/dev/null || continue
        perl -ne '
            my $email = qr/[A-Za-z0-9._%+-]+@((?:[A-Za-z0-9-]+\.)+[A-Za-z]{2,})\b/;
            while (/$email/g) {
                next if $1 =~ /(?:^|\.)example\.(?:com|org|net)$/i;
                print "$ARGV:$.: e-mail address $&\n"; $bad = 1;
            }
            while (/(?<![\w.+-])(\+[1-9]\d{0,2}[ .\/-]?(?:\(0\))?[ .\/-]?\d{1,4}(?:[ .\/-]?\d{2,4}){2,4}|0\d{2}[ .\/-]?\d{3}[ .\/-]?\d{2}[ .\/-]?\d{2})(?![\w.-])/g) {
                my $digits = ($1 =~ tr/0-9//);
                next if $digits < 9 || $digits > 15;
                print "$ARGV:$.: phone number $1\n"; $bad = 1;
            }
            END { exit($bad ? 1 : 0) }' "$file" || status=1
    done <<<"$1"
    return "$status"
}

report() {
    local name="$1" output="$2"
    echo "$name failed:"
    tail -n "$max_lines" <<<"$output"
    echo
}

stop() {
    local changed committed tested failures="" output lint_files
    changed="$(changed_files)"
    committed="$(committed_files)"
    [[ -z "$changed" && -z "$committed" ]] && exit 0
    tested="$committed"
    [[ -n "${AO_SESSION_ID:-}" ]] && tested=""

    if [[ -n "$tested" ]] && server_changed "$tested"$'\n'"$changed"; then
        output="$(run_maven -o verify)" || failures+="$(report 'mvn -o verify' "$output")"$'\n'
    elif java_changed "$changed"; then
        output="$(run_maven test-compile pmd:check)" || failures+="$(report 'mvn test-compile pmd:check' "$output")"$'\n'
    fi
    lint_files="$(ui_lint_files "$changed")"
    if [[ -n "$lint_files" ]]; then
        output="$(run_ui "$lint_files")" || failures+="$(report 'eslint (ui)' "$output")"$'\n'
    fi
    if api_contract_changed "$changed"$'\n'"$committed"; then
        output="$(run_api_check)" || failures+="$(report 'api:check (ui)' "$output")"$'\n'
    fi
    if [[ -n "$tested" ]] && ui_changed "$tested"$'\n'"$changed"; then
        output="$(run_ui_tests)" || failures+="$(report 'ng test (ui)' "$output")"$'\n'
    fi
    output="$(run_gitleaks "$changed")" || failures+="$(report 'gitleaks' "$output")"$'\n'
    output="$(run_contacts "$changed")" || failures+="$(report 'contacts' "$output")"$'\n'

    [[ -z "$failures" ]] && exit 0
    if [[ "$(jq -r '.stop_hook_active // false' <<<"$input")" == "true" ]]; then
        # The agent already had one try after a failed check; stop instead of looping and tell the user.
        jq -n --arg msg "Checks still fail after the agent's fix:"$'\n'"$failures" '{systemMessage: $msg}'
        exit 0
    fi
    echo "$failures" >&2
    exit 2
}

case "$mode" in
    start) start ;;
    stop) stop ;;
    *) echo "unknown mode: $mode" >&2; exit 1 ;;
esac
