# Development

You need Java 25, Maven 3.9+, Node 26 and Docker. Run `mvn` from the repository root: it takes the project settings of `.mvn/settings.xml` (Maven Central only), so company mirrors in your `~/.m2/settings.xml` do not matter.

```sh
docker compose up -d mongo                        # database
JOBS_PRESET=presets/example mvn spring-boot:run   # server on :8731
cd ui && npm ci && npm start                      # UI on :4200, /api proxied to :8731
```

The server started this way is the real one: an AI key saved in it creates the [master key](configuration.md#master-key) `~/.jobs-crawler/master.key`. The tests, the e2e servers and the test stand keep theirs in the temporary folder of the system (`src/test/resources/config/application.yaml`).

`mvn package` after `cd ui && npx ng build` bundles the UI into the jar.

The rules of the code are in [code-style.md](code-style.md), those of the tests in [testing.md](testing.md).

## REST contract

A server test writes `api/openapi.yaml` from the controllers and their DTOs; the UI types in `ui/src/app/api/generated/openapi.ts` are generated from it. After a change of a REST DTO one command rewrites both:

```sh
scripts/openapi.sh
```

`mvn verify` fails when `api/openapi.yaml` is stale, `npm run lint` in `ui/` when the generated types are.

## Tests

```sh
mvn test                      # server, including the architecture rules
cd ui && npm test             # UI
```

`mvn test` needs no Docker: the Mongo tests share one embedded MongoDB (`EmbeddedMongo`). The first run downloads its binaries to `~/.embedmongo`.

The regression of the duplicate rules needs labelled pairs of real vacancies, which stay out of git; without them the test is skipped: `mvn test -Dtest=DuplicateRegressionTest -Ddedup.pairs=<file>`.

How often the built-in filter rejects a vacancy it should pass is measured on made-up vacancies with the real model of the tier Balanced (`FilterMeasurement`). It costs money and needs a file that holds nothing but an API key of the provider measured; no test and no build starts it:

```sh
mvn -q spring-boot:test-run \
    -Dspring-boot.run.main-class=io.github.akolpako.jobscrawler.application.evaluation.FilterMeasurement \
    -Dspring-boot.run.arguments="/path/to/key-file --repeats=1 --limit=0.30"
```

The measurements ask Anthropic unless `--provider=openai` or `--provider=gemini` is given, which needs `--model` with an id of `src/main/resources/model/openai.json` or `gemini.json` (`--tier` is for Anthropic only). The model is asked at its default effort:

```sh
mvn -q spring-boot:test-run \
    -Dspring-boot.run.main-class=io.github.akolpako.jobscrawler.application.evaluation.FilterMeasurement \
    -Dspring-boot.run.arguments="/path/to/key-file --provider=openai --model=gpt-6-luna --repeats=1 --limit=0.30"

mvn -q spring-boot:test-run \
    -Dspring-boot.run.main-class=io.github.akolpako.jobscrawler.application.evaluation.RatingMeasurement \
    -Dspring-boot.run.arguments="/path/to/key-file --provider=openai --model=gpt-6.1-terra --set=postings --repeats=1 --limit=0.30"
```

`--repeats` is how often each vacancy is judged, 20 unless given: the pass marks are fixed for 20, so a run with fewer only shows that it works and what it costs. No call starts once `--limit` dollars are spent (0.30 unless given); the few under way are paid on top. The report has the verdicts per vacancy, the words behind every wrong one and behind every rejection of the filter that did not stand, the pass marks, the tokens and the cost; a vacancy without a verdict counts against the marks. Without a key file nothing is asked. After a change of the filter's texts compare a run before it with one after it, on the same cases (`FilterCases`).

Whether the rating step filters out a vacancy that breaks a hard rule and rates an ordinary one is measured the same way by `RatingMeasurement`, on the large model of one tier:

```sh
mvn -q spring-boot:test-run \
    -Dspring-boot.run.main-class=io.github.akolpako.jobscrawler.application.evaluation.RatingMeasurement \
    -Dspring-boot.run.arguments="/path/to/key-file --tier=economy --set=postings --repeats=1 --limit=0.10"
```

`--tier` is `economy`, `balanced` (unless given) or `quality`. `--set` is `short` (unless given: `RatingCases`, vacancies of a few lines that say plainly what decides), `postings` (`PostingCases`, made-up postings of 350 to 600 words that say it once, late and in passing) or `reworded` (`RewordedCases`, eight more of that length, where a breach is told in other words than the rule's and an ordinary vacancy uses its words); a tier has to meet the pass marks on each set alone. Two of the postings leave the verdict open by the rules themselves: they are reported apart and count for no mark. `--repeats` is 5 unless given, the number its pass marks are fixed for, and `--limit` is 0.50 dollars unless given. The report has for every vacancy what was stored, the verdict of the first answer, the number of corrections and what was refused, and at the end the longest call in seconds, to compare with the read timeout of 5 minutes. The answers of a scripted model in the tests cannot show how a real one fills the schema: after a change of `submit_rating.json`, of the rating guide, of the instruction only Claude Haiku 5.5 gets (`RatingPrompt.PLAIN_BREACH`) or of a tier's large model run it, on every set, on every tier the change reaches. The sets are small and made up: met marks show that a change did no harm on them, not how often a real posting is judged wrong.

One company brief, with its web search, is written by hand with `BriefMeasurement`. It prints the brief, the pages of the search, the tokens and the cost; `--city` is optional, `--limit` is 0.50 dollars unless given, and `--provider`, `--model` and `--tier` are as above:

```sh
mvn -q spring-boot:test-run \
    -Dspring-boot.run.main-class=io.github.akolpako.jobscrawler.application.evaluation.BriefMeasurement \
    -Dspring-boot.run.arguments="/path/to/key-file --company='<name>' --provider=openai --model=gpt-6-luna"
```

## End-to-end tests

Playwright, in `ui/e2e`:

```sh
cd ui && npm run e2e:docker                     # the whole set
cd ui && npm run e2e:docker -- review.e2e.ts    # one file; other arguments go to `playwright test` too
```

**Where things run.** The application never starts on this machine. `ui/e2e/run-in-docker.sh` builds the UI (`ui/e2e-dist`) and the server's classes (`target/e2e`) here, then starts three containers in one network namespace:

- MongoDB;
- the servers (`E2eWorkers`), with the repository mounted read-only;
- the browser of the Playwright image, as `linux/arm64` on every machine and in CI: native on an Apple chip, emulated on x86.

Only `playwright test` runs here. The namespace publishes on 127.0.0.1 only the ports of the servers (8101 and up) and a free port of the browser. The containers are removed when the script ends, also on a failure or Ctrl+C. The log of the servers stays in `ui/e2e-results/server.log`.

**Workers.** `E2E_WORKERS` of them run in parallel, 4 by default, 2 on CI. One JVM holds a server per worker: worker `i` on port `8101 + i` with database `e2e_i`, the example preset and the made-up vacancies of `E2eData`. `POST /e2e/reset` restores the data of one worker before each test; `POST /e2e/reset-empty` empties it as on a new installation, for the tests of the onboarding.

**No way out.** The sources are switched off, and the server cannot reach beyond the loopback anyway (`LoopbackOnlyProxySelector`), so no request reaches a job site. `fonts.e2e.ts` checks that no screen asks another host.

**What every screen is checked for.** axe (WCAG 2.1 AA) in all three languages; screenshots in both themes and on a phone (`ui/e2e/screenshots`), with the browser's clock on a day of the test data; ARIA snapshots of the structure (`ui/e2e/aria`). How to take them again: [testing.md](testing.md#end-to-end-tests).

## Test stand

The server and the UI of the end-to-end tests, started by hand to look at the UI on made-up data, without Docker and without your local database. It cannot reach anything outside the machine either: a collection started from the UI fails instead of reaching a job site.

```sh
scripts/stand.sh start                  # server on 8091, UI on http://localhost:4300
scripts/stand.sh reset                  # load the test data
scripts/stand.sh reset --filter-batch   # the same, and four vacancies that wait for the filter stage
scripts/stand.sh stop                   # stop what listens on the two ports
```

`start` installs the UI's dependencies in a fresh checkout, leaves both running in the background and writes their logs to `target/stand`; when a port is taken it starts nothing and says by whom. Of the four vacancies of `--filter-batch` (`E2eFilterBatch`) one passes the hard rules of the example preset and three fail. The e2e tests do not use these ports.

## Agent sessions

In a Claude Code session the hooks of `.claude/settings.json` run `scripts/agent-checks.sh` before the agent ends its turn, on what the turn changed:

- the server: Error Prone, NullAway and PMD; `ui/src`: ESLint; the REST contract: `api:check`;
- every changed file: personal contacts, and gitleaks when it is installed (`brew install gitleaks`);
- after a commit also the tests: `mvn -o verify`, `ng test`; not in a session of Agent Orchestrator (`AO_SESSION_ID` is set), where the worker runs the tests before the push and CI runs them all.

A failure goes back to the agent; if its next try still fails, the turn ends and the user sees the message.

## CI

`.github/workflows/ci-queue.yml` decides when CI runs, `ci.yml` holds its five jobs: the server, the UI, e2e (on pull requests only), the image, started with MongoDB and asked for an answer, and gitleaks over the whole history.

- A new push to a branch cancels the branch's older run. On the self-hosted runners (the repository variable `CI_RUNNER`) one run builds at a time.
- When e2e fails, its report is an artifact of the run.
- Actions are pinned to a commit SHA, which Dependabot raises; the version and SHA-256 of gitleaks are raised by hand. Its false positives go into `.gitleaks.toml` with the reason.
- Dependabot proposes updates of Maven, npm, GitHub Actions and Docker images weekly.

## curl-impersonate

LinkedIn requests go through [curl-impersonate](https://github.com/lexiforest/curl-impersonate) (MIT), which gives them the TLS and HTTP/2 fingerprint of Chrome: one process per request, with the `chrome154` profile (`jobs.linkedin.curl.path`, `target`, `ca-bundle`). The other sources use the JDK client. Without the binary the server still starts, and LinkedIn fails with the path in the run's errors.

The profile gives TLS and the HTTP/2 settings only. The headers are the server's own (`ChromeHeaders`): those of a fetch by a script of the page in Chrome 154 on macOS, in its order.

- `--http-header-order` names the order: without it the profile orders the headers its own way, even with its own headers off.
- Every cookie is a `cookie` field of its own, one `-H` each, in the order the site set them; `priority` is the last field. `--split-cookies` is not used: it splits only what `-b` gives.
- `--http2-stream-weight` gives the stream the weight of a fetch; the profile has that of a page.

`LinkedInSourceHttp2WireTest` compares all this with what the real binary sends to a local HTTP/2 server. The browser version is in `BrowserUserAgent`, shared with the requests for employers' pages and logos. Those go through the JDK client, without the TLS profile, and name the same Chrome: a company's home page and a logo with the headers of `BrowserHeaders`, the page of a posting on the employer's site (`EmployerPage`) with the `User-Agent` alone. The version is that of the TLS profile: raise it only together with the profile, to the version of the newest profile the library has, not to the newest Chrome. `CurlImpersonatePropertiesTest` fails when the two differ.

The `Dockerfile` downloads the static Linux build and checks its SHA-256. The tests take the same version through `CurlImpersonateBinary` (macOS arm64, Linux x86_64 or aarch64; any other machine fails them) into `~/.cache/jobs-crawler/curl-impersonate/<version>/`.

**Raising the version** is by hand, for a new Chrome profile or a security fix of curl or BoringSSL; Dependabot does not see it. The release has no checksum file: take the sums with `shasum -a 256` over the downloaded archives and compare them with the digest GitHub shows for each asset.

1. In the `Dockerfile`: `CURL_IMPERSONATE_VERSION` and both `CURL_IMPERSONATE_SHA256_*`.
2. In `CurlImpersonateBinary`: `VERSION` and its three sums. A test checks that the two versions are equal.
3. If the release has a newer Chrome profile: `CurlImpersonateProperties.DEFAULT_TARGET` and, only together with it, `BrowserUserAgent.VERSION` with the same number and `SEC_CH_UA` (the brand, its version and the order change too: take the value of the profile's own default headers). Then the profile and the version named above and the tests that name them.
4. Compare what the old and the new binary and profile send to a local server with the arguments of `CurlCommand`: the TLS ClientHello, the HTTP/2 settings and the fields. A release may change a profile without naming it.

The image carries the licence texts of curl-impersonate and of its statically linked LGPL-3.0+/GPL-2.0+ components (libidn2) in `/usr/local/share/licenses/curl-impersonate/`. The project publishes neither the image nor the jar: each user builds them on their own machine.

## Versions

A version is a tag `vX.Y.Z` on `main`, set by the owner, never by a pull request. Users install and update to the newest tag, so what lies on `main` after it reaches them only with the next version. The number lives only in the tag: `pom.xml` and `ui/package.json` keep theirs, and the application shows none.

1. `scripts/release.sh prepare X.Y.Z` opens a pull request that renames Unreleased of `CHANGELOG.md` to the version with its date, puts an empty Unreleased above it, and changes nothing else.
2. After its merge `scripts/release.sh tag` checks the tag, Unreleased and CI, asks, and pushes only the tag, on the head of `main`.

CI must be green on that commit. A commit of only `*.md` files starts no run, so for it the last run before it counts, provided every commit since changed only `*.md` files.
