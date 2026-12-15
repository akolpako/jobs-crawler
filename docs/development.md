# Development

Requirements: Java 25, Maven 3.9+, Node 26, Docker (MongoDB for the local server).

Maven runs with the project settings in `.mvn/settings.xml` (Maven Central only), so a machine-wide `~/.m2/settings.xml` with company mirrors does not affect the build. Run `mvn` from the repository root.

Code style, including the nullness rules the build enforces: [CONTRIBUTING.md](../CONTRIBUTING.md).

```sh
docker compose up -d mongo    # database
JOBS_PRESET=presets/example mvn spring-boot:run   # server on :8731
cd ui && npm ci && npm start  # UI on :4200, /api proxied to :8731
```

The REST contract is `api/openapi.yaml`, written by a server test from the controllers and their DTOs; the UI types in `ui/src/app/api/generated/openapi.ts` are generated from it. After a change of a REST DTO one command rewrites both, and `git diff` then shows how the contract changed:

```sh
scripts/openapi.sh
```

`mvn verify` fails when `api/openapi.yaml` is stale, `npm run lint` in `ui/` when the generated types are.

Tests:

```sh
mvn test                      # server, including architecture rules
cd ui && npm test             # UI
```

The regression of the duplicate rules runs on labelled pairs of real vacancies, which stay out of git; with the file at `local/dedup/pairs.json`: `mvn test -Dtest=DuplicateRegressionTest -Ddedup.pairs=local/dedup/pairs.json`. Without the property the test is skipped.

`mvn test` needs no Docker: Mongo tests share one embedded MongoDB that is emptied before each test (`EmbeddedMongo`). The first run downloads the MongoDB binaries to `~/.embedmongo`.

End-to-end tests of the UI (Playwright, `ui/e2e`):

```sh
cd ui && npm run e2e:docker                     # the whole set
cd ui && npm run e2e:docker -- review.e2e.ts    # one file; other arguments go to `playwright test` too
```

The e2e tests never start the application on this machine: the server, the database and the browser run in Docker, and only the tests run here. This machine builds the UI (`ng build --configuration development` into `ui/e2e-dist`) and the server's classes with the jars of their class path (`target/e2e`); `ui/e2e/run-in-docker.sh` then runs three containers that share one network namespace: MongoDB (`mongo:8`), the servers (`E2eWorkers` from the server's test sources in `eclipse-temurin:25-jre-alpine`, the repository mounted read-only) and the browser server of `mcr.microsoft.com/playwright` in the version of `@playwright/test` (as `linux/arm64`, the platform of CI: native on an Apple chip, emulated on an x86 machine), to which the tests connect. The namespace publishes on 127.0.0.1 only the ports of the servers and a free port of the browser server; the browser reaches the servers on its loopback at the same addresses as the tests. The containers have memory limits and are removed when the script ends, also on a failure or Ctrl+C; the log of the servers is kept in `ui/e2e-results/server.log`.

The tests run in parallel workers, `E2E_WORKERS` of them (4 by default, 2 on CI). `E2eWorkers` is one JVM holding one `E2eServer` per worker, worker `i` on port `8101 + i` with its own database `e2e_i` on the MongoDB of the containers, the example preset and fixed vacancies (`E2eData`), each serving that build of the UI itself, so no UI dev server runs. Before each test `POST /e2e/reset` restores the data of its worker's database only; `POST /e2e/reset-empty` instead empties it as on a new installation without a preset (no settings, sources or criteria), for the tests of the onboarding, and the next `/e2e/reset` brings the preset back; the sources of the test data are switched off, and the server cannot reach beyond the loopback anyway (`LoopbackOnlyProxySelector`), so no request reaches a job site. The fonts are files of the build (`ui/public`), and `fonts.e2e.ts` checks that no screen asks a host other than the one it came from. Every screen, Onboarding and the parts of Settings included, is checked by axe (WCAG 2.1 AA, colour contrast included), in English and in Russian and German too; the screenshots of the screens in both themes and on a phone are in `ui/e2e/screenshots`; the browser's clock of those shots stands on a day of the test data, so "today" and "this week" read the same on any day. A screenshot fails at 100 differing pixels, not at a share of the page: one word changed in a row is about 300. ARIA snapshots (`ui/e2e/aria`) keep the structure of the lists and panes of Review, Evaluate, Collect, Prepare, Applied, Companies, Vacancy and Digest and of the first page of Onboarding: every element on every level, regardless of fonts. They are Linux baselines, taken and compared in the Playwright image; a browser on macOS renders fonts differently. After an intended change of the look or the structure, `npm run e2e:docker -- --update-snapshots=changed` writes the ones that differ again; look at each before committing it. A new ARIA snapshot is written with `--update-snapshots=missing`. The test stand below (8091, 4300) is a separate thing and is not used by the tests.

## Test stand

The server and the UI of the end-to-end tests, started by hand to look at the UI in a browser on invented data, without Docker and without the database of the local server. `E2eServer` cannot reach anything outside the machine, however it is started: every connection to a host other than `localhost` or a loopback address goes to a refused port on the loopback (`LoopbackOnlyProxySelector`), so a collection started from the UI fails instead of reaching a job site. The curl-impersonate process of LinkedIn takes its proxy from the same selector, so it ends at that port too. The embedded MongoDB starts before the block, so its first download still works.

`scripts/stand.sh` runs it, on the ports 8091 (server) and 4300 (UI):

```sh
scripts/stand.sh start                  # start both, wait until they answer
scripts/stand.sh reset                  # load the test data
scripts/stand.sh reset --filter-batch   # load the test data and the batch for the filter stage
scripts/stand.sh stop                   # stop what listens on the two ports
```

`start` starts nothing when one of the ports is taken and says by whom; otherwise it leaves both running in the background, with their logs in `target/stand`, and prints the address of the page, <http://localhost:4300>. In a fresh checkout it installs the UI's dependencies first (`npm ci`).

The server starts with the example preset only; `reset` loads the vacancies of the tests (`E2eData`) and restores them later. None of them waits for the filter stage; to try it, `reset --filter-batch` adds four downloaded vacancies with invented texts (`E2eFilterBatch`): on the example preset one fails Language and Employment, one Level, one passes and one fails Country.

`stop` also checks that both ports are free again. The e2e tests do not use the stand's ports (their servers listen on 8101 and up), so a stand left running does not affect them.

`mvn package` after `cd ui && npx ng build` bundles the UI into the jar.

In a Claude Code session the hooks of `.claude/settings.json` run `scripts/agent-checks.sh` before the agent ends its turn: `mvn test-compile pmd:check` (Error Prone, NullAway, PMD) when the turn changed the server, ESLint on the changed files of `ui/src`, and gitleaks on every changed file when it is installed (`brew install gitleaks`). Changes are counted from the commit the turn started on, so a commit made during the turn is checked too. A turn that made a commit runs the tests too: `mvn -o verify` instead of the compile when the server changed, `ng test --watch=false` when `ui/` changed; a turn without a commit does not, so it ends as fast as before. A failure goes back to the agent with the PMD, compiler, ESLint or test message; if its next try still fails, the turn ends and the message is shown to the user.

CI (`.github/workflows/ci.yml`) runs on pull requests and on every push to `main`: `mvn verify`, then in `ui/` `npm run lint` (freshness of the generated API types, then `ng lint`), `ng test`, `ng build` and, except on a push to `main`, `npm run e2e:docker` with the screenshots on an arm64 machine (report uploaded as an artifact when they fail); the image of `docker-compose.yml` built and started with MongoDB, schedule off, answering `GET /api/pipeline` and running `curl-impersonate --version` inside; and gitleaks over the whole history, its archive checked against the SHA-256 in the workflow. The triggers are in `.github/workflows/ci-queue.yml`, which calls `ci.yml`: on the self-hosted runners (the repository variable `CI_RUNNER`) one run builds at a time and the others wait their turn in the order they came, and a new push to a branch cancels that branch's older run, running or waiting. Actions are pinned to a commit SHA with the version in a comment, which Dependabot raises; the version and SHA-256 of gitleaks are raised by hand. False positives of gitleaks go into `.gitleaks.toml` with the reason. Dependabot (`.github/dependabot.yml`) proposes updates of Maven, npm, GitHub Actions and Docker images weekly, minor and patch updates of one ecosystem in one PR.

LinkedIn requests go through [curl-impersonate](https://github.com/lexiforest/curl-impersonate) (MIT), which gives them the TLS and HTTP/2 fingerprint of Chrome. Each LinkedIn request is one curl-impersonate process with the `chrome152_macos` profile (`jobs.linkedin.curl.path`, `target`, `ca-bundle`; the image's binary by default) and the headers of a Chrome fetch from the search page in Chrome's order; the other sources keep the JDK client. A machine without the binary at that path still starts: LinkedIn fails with the path in the run's errors. The `Dockerfile` downloads the static Linux build of its architecture, checks it against the SHA-256 in `ARG CURL_IMPERSONATE_SHA256_*` (the release publishes no checksums of its own), and puts it in `/usr/local/bin/curl-impersonate` with its licence texts in `/usr/local/share/licenses/curl-impersonate/`. The tests take the same version through `CurlImpersonateBinary` (`src/test`, next to the LinkedIn tests): it downloads the archive of the machine (macOS arm64, Linux x86_64 or aarch64; any other fails the test) into `~/.cache/jobs-crawler/curl-impersonate/<version>/` and checks its SHA-256; CI caches that folder. Dependabot does not see the archive, so the version is raised by hand when a release brings a new Chrome profile or a security fix of curl or BoringSSL: change `CURL_IMPERSONATE_VERSION` and both sums in the `Dockerfile` and `VERSION` and the three sums in `CurlImpersonateBinary` (a test checks the two versions are equal), the sums taken with `shasum -a 256` over the downloaded archives. Licences: the image carries the licence texts of curl-impersonate (MIT) and of its statically linked LGPL-3.0+/GPL-2.0+ components (libidn2). The project publishes neither the image nor the jar: each user builds them on their own machine.
