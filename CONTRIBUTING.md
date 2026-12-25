# Contributing

## How to contribute

- **A bug or a site that stopped working** is an issue first: what the run or the screen says, word for word, and no text of a vacancy.
- **A new site or a new country** is an issue before it is code. Whether a site is taken depends on its terms of use, and that is the owner's decision. A country is a small file: [docs/countries.md](docs/countries.md); a site is one adapter: [docs/architecture.md](docs/architecture.md#adding-a-site).
- **A small fix** needs no issue: open the pull request.
- **Your contribution is under Apache-2.0**, the licence of the repository. Send only what you wrote yourself.

Before you write code, read what your change touches:

| Read | For |
|---|---|
| [docs/development.md](docs/development.md) | building, running and testing: Java 25, Maven, Node 26, Docker |
| [docs/code-style.md](docs/code-style.md) | the server: nullness, state, stored data, design |
| [docs/testing.md](docs/testing.md) | any test |
| [docs/ui-rules.md](docs/ui-rules.md), whole, and [ui/CLAUDE.md](ui/CLAUDE.md) | any change of the interface |

The build checks about half of these rules; the review checks the rest.

## What never goes into the repository

The repository is public. What lands in it, in a file, a commit message, a pull request or an issue, stays readable for good.

- **No personal data.** Names, e-mail addresses and phone numbers of real people stay out; a contact in an example is on `example.com`. Nothing in CI looks for them, so read your own diff; in an agent session `scripts/agent-checks.sh` refuses a changed file with an address outside `example.com`, `example.org` and `example.net` or with a phone number.
- **No content of others.** Texts of vacancies, saved answers and pages of sites, companies' logos and screenshots with real data stay out. A test answer keeps the structure of the site's answer, and every text, name, number and address in it is made up.
- **No real companies** in tests, mockups, e2e data and screenshots: their names are made up.
- **No story of your own requests.** Dates of checks, numbers of requests, blocks and addresses stay out of the documentation, code comments, commit messages and the texts of pull requests and issues. Documents describe what the program does, not what one run of it met.
- **Dependencies under a permissive licence.** A new library in the product is under Apache-2.0, MIT, BSD, EPL or a licence as permissive; GPL, AGPL, SSPL and "noncommercial" licences are not taken. The description of the change names the licence.
- **Data files, fonts and pictures only with a licence that allows redistribution.** The licence text lies next to the file, and a line in the root `NOTICE` names it.
- **No code copied from other projects.** Ideas and facts are taken from them, never their code.
- **No logos of the job sites, no published builds.** Marks of the AI providers from Simple Icons are allowed, only to name the provider. The jar and the images are built by each user and are not published.
- **A new site adapter** must be switched off by default, send an honest `User-Agent` (the server's own name, `CrawlerUserAgent`) and be written after reading the site's terms. This is a requirement, not advice: only the owner decides an exception, not the author of the adapter and not a reviewer. The existing exceptions are LinkedIn, asked with the TLS and HTTP/2 fingerprint and the headers of Chrome, and the requests for employers' pages and logos, which name the same Chrome: [curl-impersonate](docs/development.md#curl-impersonate).
- **Pictures of the app come from the test data.** The screenshots of the tests and the pictures of the README are taken from `E2eData` and `ReadmeData`, never from an installation in use: [docs/images/README.md](docs/images/README.md).

Wrong:

```json
{"title": "Senior Java Engineer", "company": "<a real employer>",
 "contact": "<the recruiter's real name and address>"}
```

Right:

```json
{"title": "Senior Java Engineer", "company": "Example Systems AG",
 "contact": "jobs@example.com"}
```

## Commits and pull requests

- **One piece of work, one pull request** to `main`, from a branch. Its description says what changes for the user and which decisions were taken. The owner merges it.
- **Subject of a commit up to 72 characters:** what was done, in English, imperative or a noun phrase, no period at the end: `Undo for a removed hard rule`. Details go in the body, after a blank line, wrapped at 72: what changed for the user, the decisions taken, what old documents do without a migration.
- **One piece of work, one commit** where possible; a review fix of it is its own commit.
- **A change a user would notice has a line in `CHANGELOG.md`** under Unreleased, in the same pull request, and under **Updating** what it asks of them: a copy of the skill to make again, a setting to check, a change of the stored documents (a schema step) so that they take the backup seriously. Nothing to do is also an answer. Versions are set by the owner: [docs/development.md](docs/development.md#versions).
- **`README.md` is the main one; `README.de.md`, `README.ru.md` and `README.es.md` say the same.** A change of its content goes into all three in the same pull request, at the same place; a correction of the English wording alone does not.
  - Commands, links and pictures are copied as they are. A changed heading changes the `#anchor` links to it in that file.
  - Text you can translate, you translate. Names of screens and buttons in German and Russian are those of `ui/src/app/i18n/`; Spanish keeps the English ones.
  - Text you cannot translate goes in as the new English sentence, in place of the old translation: an English sentence is seen, an outdated one is not. A machine translation will do too, except in the warnings, "Your data" and the Disclaimer.
  - The description of the pull request names each file with English left in it or a machine translation nobody has checked.
- **Done means merged and green.** A piece of work is finished when its pull request is merged and CI on `main` is green; a red run is fixed before the next one.

## Checks before a push

- **Everything passes locally first:** `mvn verify`, and in `ui/` `npm run lint`, `ng test`, `ng build` and the whole `npm run e2e:docker`. While working run only the e2e files you touched (`npm run e2e:docker -- review.e2e.ts`); the whole set runs once, before the first push.
- **Java is formatted** by palantir-java-format: `mvn spotless:apply`; `mvn verify` fails on unformatted code.
- **A changed REST DTO is regenerated:** `scripts/openapi.sh` rewrites `api/openapi.yaml` and `ui/src/app/api/generated/openapi.ts`; both go into the same commit. `mvn verify` and `npm run lint` fail on a stale one.
- **A changed look takes the pictures again:** the e2e screenshots ([docs/testing.md](docs/testing.md#end-to-end-tests)) and those of the README, `scripts/readme-images.sh` (a few minutes, needs ffmpeg; CI does not run it). Look at each picture before committing it.
- **Few pushes.** Each one to a pull request starts a full CI run of about 11 minutes, e2e included, so the fixes of one round go out together. A change of only `*.md` files starts no CI.
