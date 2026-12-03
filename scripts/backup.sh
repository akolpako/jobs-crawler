#!/usr/bin/env bash
# Dumps a database of the compose MongoDB into one gzipped archive.
#
#   backup.sh <directory> [database]   database defaults to jobs
#
# Writes <directory>/<database>-<yyyy-MM-dd-HHmmss>.archive.gz and prints its path. The archive is a mongodump
# archive, read back by restore.sh; it is not the export of the UI. Run from the repository root with the
# mongo service of docker-compose.yml up.
set -euo pipefail

dir="${1:?usage: backup.sh <directory> [database]}"
db="${2:-jobs}"

mkdir -p "$dir"
file="$dir/$db-$(date +%Y-%m-%d-%H%M%S).archive.gz"
partial="$file.partial"
trap 'rm -f "$partial"' EXIT

docker compose exec -T mongo mongodump --quiet --archive --gzip --db "$db" >"$partial"
if [[ ! -s "$partial" ]]; then
    echo "backup.sh: mongodump wrote nothing for database $db" >&2
    exit 1
fi
mv "$partial" "$file"
echo "$file"
