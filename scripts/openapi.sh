#!/usr/bin/env bash
# Rewrites the REST contract api/openapi.yaml from the server test, then the UI types generated from it.
set -euo pipefail
cd "$(dirname "$0")/.."
mvn -q -ntp test -Dtest=OpenApiDocumentTest -Dsurefire.failIfNoSpecifiedTests=false -Dopenapi.update=true
npm --prefix ui run api:types
