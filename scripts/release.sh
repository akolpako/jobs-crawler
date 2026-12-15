#!/usr/bin/env bash
# Sets a version in two steps, because main takes changes only by pull request (docs/development.md "Versions").
#
#   release.sh prepare X.Y.Z   from a fresh origin/main makes the branch release/X.Y.Z in which Unreleased of
#                              CHANGELOG.md becomes "## X.Y.Z - <today>" with a new empty Unreleased above it,
#                              pushes the branch and opens a pull request with gh. Never pushes to main, never merges.
#   release.sh tag             after the merge: takes the newest version of CHANGELOG.md on origin/main, checks that
#                              its tag is free, that Unreleased is empty and that CI is green, asks, then creates
#                              the annotated tag vX.Y.Z on the head of origin/main and pushes only that tag.
#
# CI is green when the run of the commit succeeded or, when every commit since the last run changed only *.md
# files (which start no run), when that last run did. The tag is the only place of the number: pom.xml and
# ui/package.json stay as they are, and no GitHub Release is made.
#
# Nothing here touches the working tree, the current branch or uncommitted changes: files are read from git
# objects, and the one change of a file happens in a temporary worktree that is removed at the end.
# Run by hand from a clone of the repository with gh signed in. Works with the bash 3.2 of macOS.
set -euo pipefail
cd "$(dirname "$0")/.."

version_pattern='^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$'
placeholder='Nothing yet.'
main_ref=refs/remotes/origin/main
tmp=""
base=""

usage() {
    local text="usage: scripts/release.sh prepare X.Y.Z   open the pull request that names the version in CHANGELOG.md
       scripts/release.sh tag             after its merge: set the tag vX.Y.Z on origin/main"
    if [[ "${1:-2}" == 0 ]]; then
        echo "$text"
        exit 0
    fi
    echo "$text" >&2
    exit 2
}

fail() {
    echo "release.sh: $*" >&2
    exit 1
}

cleanup() {
    [[ -n "$tmp" ]] || return 0
    git worktree remove --force "$tmp/tree" >/dev/null 2>&1 || true
    rm -rf "$tmp"
    git worktree prune
}

require_gh() {
    command -v gh >/dev/null || fail "gh is not installed (https://cli.github.com)"
    gh auth status >/dev/null 2>&1 || fail "gh is not signed in: run gh auth login"
}

# Fetches main only and sets base to its commit; no tag and no other branch is fetched.
fetch_main() {
    git fetch -q --no-tags origin "+refs/heads/main:$main_ref" || fail "cannot fetch main from origin"
    base="$(git rev-parse "$main_ref")"
}

# Succeeds when version $1 is higher than version $2, both X.Y.Z.
version_gt() {
    local a1 a2 a3 b1 b2 b3
    IFS=. read -r a1 a2 a3 <<<"$1"
    IFS=. read -r b1 b2 b3 <<<"$2"
    if ((10#$a1 != 10#$b1)); then
        ((10#$a1 > 10#$b1)) && return 0 || return 1
    fi
    if ((10#$a2 != 10#$b2)); then
        ((10#$a2 > 10#$b2)) && return 0 || return 1
    fi
    ((10#$a3 > 10#$b3)) && return 0 || return 1
}

# The versions of the tags vX.Y.Z here and on origin, one per line, without the v.
tag_versions() {
    local remote
    remote="$(git ls-remote --tags --refs origin 'refs/tags/v*')" || fail "cannot read the tags of origin"
    {
        git tag --list 'v*'
        awk '{ sub(".*refs/tags/", ""); print }' <<<"$remote"
    } | sed -n 's/^v//p' | grep -E "$version_pattern" || true
}

# The highest version of those tags; empty without any.
newest_tag() {
    local newest="" candidate
    for candidate in $(tag_versions); do
        if [[ -z "$newest" ]] || version_gt "$candidate" "$newest"; then
            newest="$candidate"
        fi
    done
    echo "$newest"
}

# Fails unless the tag of version $1 exists nowhere and the version is higher than every tag.
require_free_version() {
    local tag="v$1" latest
    if git rev-parse -q --verify "refs/tags/$tag" >/dev/null; then
        fail "the tag $tag exists in this repository"
    fi
    [[ -z "$(git ls-remote --tags origin "refs/tags/$tag")" ]] || fail "the tag $tag exists on origin"
    latest="$(newest_tag)"
    if [[ -n "$latest" ]] && ! version_gt "$1" "$latest"; then
        fail "$1 is not higher than the newest tag v$latest"
    fi
}

# Writes CHANGELOG.md of the commit $base to $tmp/CHANGELOG.md.
read_changelog() {
    tmp="$(mktemp -d "${TMPDIR:-/tmp}/release.XXXXXX")"
    git show "$base:CHANGELOG.md" >"$tmp/CHANGELOG.md" 2>/dev/null || fail "no CHANGELOG.md on origin/main"
    grep -qx '## Unreleased' "$tmp/CHANGELOG.md" || fail "CHANGELOG.md on origin/main has no '## Unreleased' heading"
}

# What stands under Unreleased besides blank lines and the placeholder; nothing when it is empty.
unreleased_text() {
    awk '/^## / { inside = ($0 == "## Unreleased"); next } inside' "$tmp/CHANGELOG.md" \
        | grep -v '^[[:space:]]*$' | grep -vxF "$placeholder" || true
}

# The newest version section of CHANGELOG.md, without the number of any other.
newest_changelog_version() {
    awk '/^## [0-9]+\.[0-9]+\.[0-9]+ - / { print $2; exit }' "$tmp/CHANGELOG.md"
}

prepare() {
    local version="${1:-}" branch tree
    [[ -n "$version" ]] || fail "no version: scripts/release.sh prepare X.Y.Z"
    [[ "$version" =~ $version_pattern ]] || fail "'$version' is not a version: write three numbers, X.Y.Z, without a v"
    branch="release/$version"

    require_gh
    fetch_main
    require_free_version "$version"
    read_changelog
    [[ -n "$(unreleased_text)" ]] || fail "Unreleased of CHANGELOG.md on origin/main is empty: there is nothing to release"
    ! grep -q "^## $version - " "$tmp/CHANGELOG.md" || fail "CHANGELOG.md on origin/main has the section $version already"
    [[ -z "$(git ls-remote --heads origin "refs/heads/$branch")" ]] || fail "the branch $branch exists on origin"

    tree="$tmp/tree"
    git worktree add -q --detach "$tree" "$base"
    awk -v version="$version" -v today="$(date +%Y-%m-%d)" -v placeholder="$placeholder" '
        $0 == "## Unreleased" && !done {
            print; print ""; print placeholder; print ""; print "## " version " - " today
            done = 1
            next
        }
        { print }' "$tmp/CHANGELOG.md" >"$tree/CHANGELOG.md"
    git -C "$tree" add CHANGELOG.md
    git -C "$tree" commit -q -m "Release $version" \
        -m "Unreleased of CHANGELOG.md becomes $version. The tag v$version is set after the merge: scripts/release.sh tag."
    git -C "$tree" push -q origin "HEAD:refs/heads/$branch"
    (cd "$tree" && gh pr create --base main --head "$branch" --title "Release $version" --body "$(
        printf '%s\n' "Unreleased of \`CHANGELOG.md\` becomes \`$version\` and a new empty Unreleased stands above it." \
            "It changes only \`*.md\`, so it starts no CI run." \
            "After the merge the owner runs \`scripts/release.sh tag\`, which sets \`v$version\` on the head of \`main\`."
    )") || fail "the branch $branch is pushed, but gh could not open the pull request"
}

# Prints "<status> <url>" of the CI run that counts for commit $1, or fails with the reason.
ci_run_of() {
    local sha="$1" runs run_sha run_status run_conclusion run_url changed=""
    runs="$(gh run list --branch main --workflow ci-queue.yml --limit 100 \
        --json headSha,status,conclusion,url \
        --jq '.[] | [.headSha, .status, (if (.conclusion // "") == "" then "-" else .conclusion end), .url] | join(" ")')" \
        || fail "cannot list the CI runs of main with gh"
    while read -r run_sha run_status run_conclusion run_url; do
        [[ -n "$run_sha" ]] || continue
        if [[ "$run_sha" != "$sha" ]]; then
            git merge-base --is-ancestor "$run_sha" "$sha" 2>/dev/null || continue
            changed="$(git diff --name-only "$run_sha" "$sha" | grep -v '\.md$' || true)"
            [[ -z "$changed" ]] || fail "no CI run for ${sha:0:7}: the last run before it is of ${run_sha:0:7} and files other than *.md changed since"
        fi
        [[ "$run_status" == "completed" ]] || fail "CI is still running ($run_status): $run_url"
        [[ "$run_conclusion" == "success" ]] || fail "CI is not green ($run_conclusion): $run_url"
        echo "$run_url"
        return 0
    done <<<"$runs"
    fail "no CI run found for ${sha:0:7} or before it"
}

tag() {
    local version tag_name sha subject ci answer
    require_gh
    fetch_main
    read_changelog
    version="$(newest_changelog_version)"
    [[ -n "$version" ]] || fail "CHANGELOG.md on origin/main has no version section"
    [[ "$version" =~ $version_pattern ]] || fail "'$version' in CHANGELOG.md is not a version X.Y.Z"
    tag_name="v$version"
    require_free_version "$version"
    [[ -z "$(unreleased_text)" ]] || fail "Unreleased of CHANGELOG.md on origin/main is not empty: $tag_name would carry changes its section does not name"
    sha="$base"
    subject="$(git log -1 --format=%s "$sha")"
    ci="$(ci_run_of "$sha")"

    echo "Version  $version"
    echo "Commit   ${sha:0:7} $subject"
    echo "CI       green: $ci"
    printf 'Create the tag %s and push it to origin? [y/N] ' "$tag_name" >&2
    read -r answer || answer=""
    [[ "$answer" == "y" || "$answer" == "yes" ]] || fail "not confirmed, nothing was changed"

    git tag -a "$tag_name" -m "Version $version" "$sha"
    if ! git push -q origin "refs/tags/$tag_name"; then
        git tag -d "$tag_name" >/dev/null
        fail "cannot push $tag_name to origin; the local tag is removed"
    fi
    echo "pushed $tag_name"
}

trap cleanup EXIT
trap 'exit 130' INT TERM

case "${1:-}" in
    -h | --help) usage 0 ;;
    prepare) [[ $# -le 2 ]] || usage; prepare "${2:-}" ;;
    tag) [[ $# -eq 1 ]] || usage; tag ;;
    *) usage ;;
esac
