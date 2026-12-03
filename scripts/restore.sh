#!/usr/bin/env bash
# Restores an archive of backup.sh into a named database of the compose MongoDB.
#
#   restore.sh <archive> <database> [source database]   source defaults to jobs
#
# The collections of the target database that the archive holds are dropped and written again, so the
# target ends up as the source was at the time of the backup. Restoring into jobs, the database of the
# running app, asks for confirmation first. Run from the repository root with the mongo service up.
set -euo pipefail

archive="${1:?usage: restore.sh <archive> <database> [source database]}"
target="${2:?usage: restore.sh <archive> <database> [source database]}"
source="${3:-jobs}"

if [[ ! -s "$archive" ]]; then
    echo "restore.sh: no archive at $archive" >&2
    exit 1
fi
if [[ "$target" == "jobs" ]]; then
    read -r -p "Replace the collections of database jobs with $archive? [y/N] " answer
    [[ "$answer" == "y" ]] || exit 1
fi

# The schema number belongs to the documents: an archive from before the schema collection must not inherit the
# target's number, or the schema steps would skip the restored documents. An archive that has one brings it back.
docker compose exec -T mongo mongosh --quiet "$target" --eval 'db.schema.drop()' >/dev/null
docker compose exec -T mongo mongorestore --quiet --archive --gzip --drop \
    --nsFrom "$source.*" --nsTo "$target.*" <"$archive"
echo "restored $archive into $target"
