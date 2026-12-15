# jobs-crawler

Collects job vacancies from job sites, filters out the ones that do not fit, and ranks the rest.
An agent connects over MCP to evaluate vacancies; a web UI shows the results and holds all settings.
Each user runs their own copy: nothing in the code is specific to one person's search.

> **Disclaimer.** jobs-crawler is an independent open-source project, built for one person's own job search. It is not affiliated with, authorized or endorsed by LinkedIn, JobCloud (jobs.ch), SwissDevJobs or Cyberempleo S.L. (Tecnoempleo); their names are trademarks of their owners. Every source is off until you switch it on. Some sites forbid automated access in their terms of use: read them first. Complying with them and with the law of your country is your sole responsibility. What the tool collects stays on your machine and is not meant to be republished or resold. The software comes with no warranty (see LICENSE). If you operate one of these sites and want it removed, open an issue.

## Run

```sh
git clone https://github.com/akolpako/jobs-crawler.git
cd jobs-crawler
git checkout "$(git tag --sort=-v:refname | head -n 1)"   # the newest version
docker compose up -d --build
```

Opens on <http://localhost:8731>. Both ports (`8731` app, `27731` MongoDB; inside the compose network MongoDB stays on `27017`) are bound to localhost only. The server itself listens on `127.0.0.1` (`server.address`), so a jar started from the IDE is not reachable from the network either; the container sets `SERVER_ADDRESS=0.0.0.0` behind its localhost-only port.

`GET /actuator/health` answers `UP` with the one component `mongo` while MongoDB answers a ping, and `503` `DOWN` when it does not; the `healthcheck` of `app` in `docker-compose.yml` calls it, so `docker compose ps` shows `healthy`. No other actuator endpoint is exposed. Without MongoDB at start the server stops after 30 seconds and compose restarts it; when MongoDB goes away while it runs, the REST API answers `500` until it is back. At the end of each run of a source the log has one `INFO` line with its status, counters and marks.

### Language

The interface speaks the main language of the settings: English, Russian or German (`language`: `en`, `ru`, `de`), English while there are no settings. It is chosen in Settings → Language and applies at once, without a reload; the server's refusals follow it too. Importing a configuration takes the language of the archive. Dates and numbers are written the way the language writes them. The texts of the interface live in `ui/src/app/i18n/` (`en.ts`, `ru.ts`, `de.ts`).

### Backup

```sh
scripts/backup.sh ~/backups/jobs                # writes ~/backups/jobs/jobs-<date>-<time>.archive.gz
scripts/restore.sh <archive> jobs_copy          # the archive into database jobs_copy
```

`backup.sh` dumps the database `jobs` of the compose MongoDB (another one as the second argument) into one gzipped `mongodump` archive; `restore.sh` drops the collections the archive holds in the named database, and always its `schema` collection, so the schema number comes only from the archive (an archive without one goes through every schema step on the next start), and writes them back, renaming the database on the way, so a copy can be checked by a second server (`SPRING_MONGODB_URI=mongodb://localhost:27731/jobs_copy java -jar target/jobs-crawler.jar --server.port=8732`). Restoring into `jobs` asks first. Take a backup before rebuilding the app and before an upgrade that changes stored documents. The archive is a copy of the database for this server, not the export of the UI. It holds no key of an AI provider: `model_keys` stays out of the backup and keeps its value through a restore. It does hold your CV and the recommendations on it (`cv`, `cv_files`, `cv_fits`): personal data, keep the archive to yourself.

### Update

A version is a tag `vX.Y.Z`; `main` between two tags holds work that is not released yet. Install and update to the newest tag the same way: take a backup (see [Backup](#backup)), then

```sh
git fetch --tags
git checkout "$(git tag --sort=-v:refname | head -n 1)"
docker compose up -d --build
```

On start the server brings the database forward to its own schema, and an older server does not start on a newer database: a server from a tag can refuse a database that `main` has already moved on, and the way back is the backup. What each version changed, and what it asks of you: [CHANGELOG.md](CHANGELOG.md).

### Preset

On every start the server reads the preset directory named by the `JOBS_PRESET` environment variable (search queries, limits, title rules, criteria and companies) and adds what the database lacks: the settings when there are none, each source whose id is not stored, the criteria when no version is stored, and each company the database knows by none of its names or aliases. What the database has is never replaced. A source the preset lists is therefore added again on the next start, even after it was removed in Settings. Without the variable, or with it empty, nothing is loaded, and the first start of a new installation opens the onboarding in the UI, which asks for the settings, the sources and the criteria. A preset that cannot be read stops the server with a message naming the file and line. Settings without `language` are English.

A preset is for a copy brought up without hands. `docker compose` loads one only when `JOBS_PRESET_DIR` is set in `.env`; without it `JOBS_PRESET` is empty. To use a preset, copy [`presets/example`](presets/example) outside the repository, edit it and point to it:

```sh
JOBS_PRESET_DIR="/path/to/my-preset"
```

Which sites the collector reads is the user's choice in Settings → Sources, not code. On every start, after the preset, the server stores a switched off config for each source adapter the database has none for, so a new adapter shows up in Settings on its own. A config without an adapter (a preset naming a site this server cannot read) is shown read only and never collected: it gets no runs.

Changes to stored settings, sources, criteria and companies go through the UI: editing them in the preset has no effect once they are in the database. Adding a source or a company to the preset adds it on the next start. The format is described in [`presets/example/README.md`](presets/example/README.md).

`GET /api/export?scope=config` downloads what the database holds in the same format, as a zip: the sources, the settings, the active criteria and the companies without their briefs. Unpacked, it is a preset; loaded into an empty database, it gives the same configuration.

`GET /api/export?scope=full` downloads the whole database as a zip in the same layout: every collection of data as its documents are stored (canonical Extended JSON, one per line, without `_class`), including all criteria versions, briefs, logos, runs, places and the journal of duplicates. The locks (`shedLock`), the `schema` document, the settings and key of the AI and your CV (`cv`, `cv_files`, `cv_fits`) stay out; the schema number is the manifest's `schemaVersion`. An import keeps the CV of this machine, and refuses an archive that carries one of these collections. The archive is streamed as the collections are read, the manifest last, so a download cut off on the way has no manifest. It holds personal data: keep it out of the repository.

`POST /api/import/preview` and `POST /api/import` take such a zip as the `application/zip` body; the scope comes from its manifest. The preview reads and checks the whole archive and answers, for each collection of its scope, how many documents the archive holds and the database holds now, and for a `config` archive how many evaluated vacancies its criteria would send back to the checks (counted with the archive's `reevaluateDays`; none when its rules are those of the active version); it writes nothing, so the import sends the zip again. Settings → Export / import in the UI does both, with a question before the import. A `full` archive replaces the whole database: with the `collect` lock held (`409` while a collection runs) its files go into collections of their own (`import_<collection>`) and are counted against the manifest, an archive of this server's schema gets the indexes there, and only then is each renamed over the stored collection; a collection the archive leaves out ends up empty. The schema number becomes the archive's, the schema steps from it run as at start, the collect runs the archive holds `running` are failed and the indexes are created. A `config` archive replaces the settings and the sources it holds (other sources stay), saves its criteria as a new version with reevaluation, as `PUT /api/criteria` does, and adds the companies the database knows by none of their names; vacancies and the rest stay. An archive that does not match its manifest, has files in folders or unpacks to more than 1 GB is refused with `400` before anything is replaced.

### Places data

The server knows the first-level regions of every country (ISO 3166-2) with their names from Unicode CLDR, release 49 (`src/main/resources/places/cldr/`, Unicode License V3 next to them), and the cities of the world from 5000 people up from GeoNames `cities5000` (`src/main/resources/places/geonames/`). When a country first appears among the places, the server downloads the file of its towns from `https://download.geonames.org/export/dump/<country>.zip` (besides the job sites, employer pages and company logos, the only host it asks), keeps its populated places in MongoDB (`towns`, `town_files`) and downloads it again on the next place of the country after a failure or 90 days, or on Update in Settings → Places. `jobs.places.towns` changes the address; the tests read saved files instead. A country added after Onboarding, in Settings → Places, gets its places and the file of its towns the same way, but not the rest of its preset (`src/main/resources/countries/`): add its company suffixes and the words of the duplicate check to the settings with `PUT /api/settings` (`companySuffixes`, `dedupLevelWords`, `dedupReferenceLabels`). GeoNames data is licensed under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/), by [GeoNames](https://www.geonames.org).

### Company logos

A posting keeps the employer's logo the site shows with it (`sources[].logoUrl`: LinkedIn and swissdevjobs in the search, jobs.ch, LinkedIn and Tecnoempleo in the text). After a collection that is not a dry run, the server downloads the logo once for each company that has none, at most 20 a collection with a second between them, from the site's image store (`media.licdn.com`, `media.jobs.ch`, `static.swissdevjobs.ch`, `www.tecnoempleo.com/logotipos/`). A company no posting gives a logo is listed by `company_logos_missing` for the logo agent of the `/jobs` skill, which finds the company's official site and passes it to `company_save_logo` (with a square picture only when a search result shows its direct address). The server tries that picture, then reads the home page itself, after redirects and up to 1 MB, for the icon its `<head>` declares (the largest `apple-touch-icon` or `apple-touch-icon-precomposed`, otherwise the largest `icon` with `sizes` of 32 pixels or more, never an SVG), and downloads it; when the page declares none, cannot be read or its icon is refused, `/apple-touch-icon.png` and then `/favicon.ico` at the root of the site: four requests a call at most, the page and the pictures behind the same checks (web addresses only, nothing on this machine or its network, three redirects). A link that does not answer in time or answers 408, 429 or 5xx is tried again at the next collection, three times in all; any other refusal is final. PNG, JPEG, GIF, WebP and ICO are taken (ICO and WebP through the TwelveMonkeys ImageIO readers, BSD-3-Clause), SVG, files over 1 MB and pictures under 32 pixels are not. The logo is stored as a PNG of 128 by 128, fitted whole on a transparent ground, in `company_logos`; the company keeps only what was tried (`logo`), so a refused link is not downloaded again.

### Built-in evaluation

The server can evaluate the vacancies itself with a model of Anthropic, on your own API key: the hard rules and places, the rating, company briefs with web search and translations, through the same batches and checks the agent uses. Enter the key in Settings → AI (it is checked with the list of models, which spends no tokens), choose a tier of models or two models by hand, and set the limits of a run (vacancies a step, dollars a run). Play on Evaluate, in the strip and on the Digest tile, asks first and starts a run; while it goes the button stops it, and Evaluate → Runs lists the run with its models, tokens and cost. The texts of the vacancies, their role, city and company, the places of the batch, your active criteria (rules, pluses and minuses with their weights, notes) and the briefs of the companies of a batch go to `api.anthropic.com`; your applications and decision notes do not, and your CV only as the next section says. Runs start only from the button: there is no schedule. `/jobs evaluate` in the chat works as before, and evaluates the vacancies the built-in run gave up on.

### Your CV

Prepare is optional: a shortlisted vacancy can be marked as applied straight away, and the server prepares no files and no letters. On Prepare you keep one CV, a PDF or a Word file (.docx) of up to 5 MB and 10 pages, for every application; you change it yourself. The server stores it in the database, reads its text with Apache PDFBox (Apache-2.0) or, for a .docx, with the JDK, and shows without a model what an applicant tracking system sees: whether the text reads at all (a scan has none, and there is no OCR), the contacts and where they stand, the usual sections, dates, length, fonts, pictures, columns, odd characters and the language; for a vacancy, which of its words the CV has and which it lacks (no score), its language against the CV's and whether the top of the CV names the role. *Show parsed text* shows the text as the parser read it.

With a key and *CV advice* on in Settings → AI, the large model of your AI settings writes recommendations: general ones right after an upload and on *Check again*, and for one vacancy only on its button. Their quotes must stand in the CV or the vacancy word for word and their numbers in one of them, or the server sends them back and drops what still fails. Before a call the server replaces e-mail addresses, phone numbers and links in the text with `[email]`, `[phone]` and `[link]`; your name, address, employers and the rest of the text go to `api.anthropic.com` as they are, with the findings of the checks and, for a vacancy, its role, company, city and text. The file itself and its name do not. With *CV advice* off nothing of the CV leaves the machine. `/jobs prepare` in Claude Code does the same through the MCP tools below, by the same guides and checks.

The key is sent only in a header the server does not log. Two switches outside the server would still write it to a log: the JDK's `-Djdk.httpclient.HttpClient.log=headers` (the headers of every request of the JDK client, the key among them) and `DEBUG` for the MongoDB driver (`org.mongodb.driver`, the commands with the saved key). Do not turn them on while a key is stored.

### API

The UI talks to the server over REST under `/api`; errors are [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) problem details.

A refusal, something the client can fix (REST 400, 404 or 409 with its `detail`, an MCP error result with its text), comes in the main language of the settings (`language`: `en`, `ru` or `de`; English without settings). A fault of the server (REST 500 "Internal error, see the server log", the general MCP error text), Spring's own errors (an unreadable body, an unknown path) and the server log stay English.

| Request | Does |
|---|---|
| `GET /api/review` | the Review screen: new vacancies by band of the score (green, yellow, red), the highest score first, then the watch list (the rated vacancies on it, `watched`: rated for the first time while their company was watched, or put there by the user, in none of the bands; `companyWatched` says whether the company is watched now), the possible duplicates and the vacancies rejected in the last 30 days (latest rejection first, with reason and time); last collect run per source, applications this month and in total |
| `GET /api/pipeline` | the five stages (collect, evaluate, review, prepare, applied) with what waits for the user and the agent, and the list of what needs attention; `places_waiting` among it counts the spellings the agent could not mark and the places that look like another one, `proposals_waiting` (`waiting`) the proposals to change the rules that wait for the user's answer |
| `GET /api/stats?from=&to=` | numbers of a period (ISO days in the zone `schedule.zone`, default the last seven): found, passed filters, shortlisted, applied, funnel, reject reasons |
| `GET /api/runs?stage=&page=`, `GET /api/runs/{id}` | run journal, latest first; `stage=collect` gives starts of the collector with the runs of their sources, `filter` and `rating` the evaluation records |
| `POST /api/runs` | starts a collection, `202` with the run ids; `409` while one is running. Optional body `{"source": "jobsch", "dryRun": true}` |
| `POST /api/evaluation/runs`, `POST /api/evaluation/runs/{id}/stop` | starts a run of the built-in evaluation, `202` with its `runId`, the choice of models and the steps going on in the background; `400` without a key or when a model chosen by hand has no price while the money limit is above 0, `409` when nothing waits for evaluation or a run is going already. Stop asks a going run to end after the call in progress (`202` with the run), `409` for a run that ended |
| `GET /api/evaluation/skipped`, `POST /api/evaluation/skipped/reset`, `POST /api/evaluation/skipped/{vacancyId}/reset` | the vacancies the built-in evaluation gave up on (for 7 days, or until a reset or new criteria), latest refusal first, with the stage, the reason and the run; the reset lets the next run take all of them, or one, again (`204`; `409` while a run goes, and for one that is not skipped; `404` for an unknown vacancy) |
| `GET /api/vacancies?status=&group=&companyId=&source=&criterion=&launchId=&q=&page=` | vacancies in every status, newest posting first. A vacancy here, in `GET /api/vacancies/{id}` and in `GET /api/review` carries `places[]` (`id`, `name`, `code`, `path` from the country down) its city stands for, and `remoteSpelling`, the key of the spelling of its city when it means remote work (`null` otherwise); a city not recognised yet has neither. A row of the list also carries `breakdown`, the score and its parts by the criteria version it was rated by as in `GET /api/review` (`null` without a score), and `closedAt` (`null` unless `closed`); the hard rules that filtered it out (`rules`) with a few words of what the vacancy shows for each (`rulesFound`), the pluses, minuses and the agent's marks of its rating as in a Review row (`plus`, `minus`, `marks`) and when the user last shortlisted it (`shortlistedAt`). `group` is a band, `watch` for the watch list or `rated` for every rated vacancy |
| `GET /api/vacancies/closed?page=` | the vacancies the employer closed in the last 30 days while they were shortlisted, in work or ready (the list Closed by the employer of Prepare), latest closed first, as rows of `GET /api/vacancies` |
| `GET /api/vacancies/{id}` | the vacancy with text, evaluation, notes and history |
| `GET /api/reject-reasons` | the reasons to reject a vacancy, built from the active criteria (hard rules with `fail`, minuses, `other`), the most used in the last 30 days first, each with its count of those days (`recent`) |
| `PATCH /api/vacancies/{id}/status` | the user's decision: `{"status": "shortlisted"}`, `{"status": "rejected", "reason": "<reject reason key>"}`, `applied`, `new` to take back a decision (a shortlisted vacancy, or one rejected before its application was prepared, waits in Review again; the reason goes, the history keeps both moves, the statistics leave the decision out), or `fetched` to return a filtered one to the hard rules; `409` when the status does not allow it |
| `PUT /api/vacancies/{id}/watch`, `DELETE /api/vacancies/{id}/watch` | put a rated `new` vacancy on the watch list or take it back to its band, without a new rating, a vacancy of a watched company too; 409 for any other status |
| `POST /api/vacancies/{id}/decisions` | a note `{"text": "…"}` |
| `POST /api/vacancies/{id}/merge`, `DELETE /api/vacancies/{id}/duplicate`, `POST /api/vacancies/{id}/split` | merge a vacancy into another one, `{"into": "…"}` or without a body into the one it is linked to: it stays, `merged` into the primary of that one, out of the review and the evaluation; say it is not the duplicate it is linked to; split a merged vacancy off, back to the evaluation with no link left. Each call is written to the journal of duplicates (`duplicate_decisions`) |
| `GET /api/duplicates?verdict=&page=` | the pairs of the journal of duplicates by their latest decision, newest first, 50 per page, with both vacancies and the latest decision of the server (`checked`, its signals); `verdict` (repeated: `merged`, `merged_hidden`, `parallel`, `reposted`, `doubtful`, `none`, `not_duplicate`, `split`) keeps the pairs whose latest decision has one of them; `counts` gives the number of all pairs by the verdict of their latest decision, whatever `verdict` asks |
| `GET /api/duplicates/decisions?vacancyId=&otherId=` | the entries of the journal with the vacancy, oldest first; with `otherId` those of one pair |
| `POST /api/duplicates/recheck` | compares the vacancies in Review once more with the vacancies of their company by today's rules of duplicates and answers the counts by verdict; `409` while a collection runs; no request to a site |
| `GET /api/vacancies/{id}/related` | the group of similar vacancies, the vacancy included, earliest found first: every vacancy reached through merges and `duplicateOf` links in either direction, each with its tie and the latest entry of the journal on it (`null` for a link made before the journal) |
| `GET /api/vacancies/{id}/compare/{otherId}` | both texts cut into chunks by character index, `common`, `own` or `skipped` (a line our adapters append), by the same words and shingles as the check for duplicates, with the containment |
| `GET /api/companies`, `GET /api/companies/{id}` | companies with briefs |
| `GET /api/companies/logos` | the ids of the companies with a logo |
| `POST /api/companies/logos/recheck` | lists the companies whose site alone was refused for want of `/apple-touch-icon.png`, before the server read home pages, in `company_logos_missing` again and answers how many and which; a refusal of a picture stays, a second call lists none; no request to a site |
| `GET /api/companies/{id}/logo` | the company's logo, a PNG of 128 by 128 pixels; `404` when it has none (`logo: false` in the company), and the UI shows the letters of its name |
| `POST /api/companies`, `PUT /api/companies/{id}` | name, aliases, `blocked{reason}`, `watch` (true or false), `target{city, careersUrl}`; a block carries over to the company's vacancies; a watch puts a vacancy on the watch list at its first rating and moves none already rated |
| `POST /api/companies/{id}/merge` | merges another record of the same company, `{"companyId": "…"}`: its names become aliases, its vacancies and applications move over |
| `GET /api/criteria`, `PUT /api/criteria?reevaluate=` | active criteria with the weights of the pluses and minuses and the bands of the score; saving makes a new version and, unless `reevaluate=false`, sends evaluated vacancies back to the hard rules. A save carries `version`, the active version the criteria were made from (`0` while none are saved); when another version is active by then, it is refused with `409`. Hard rules are `hardRules[{key, label, fail, unclear, pass}]`; a rule sent without `key` gets one made of its label, which never changes after. A save that changes only weights or labels sends nothing back: the evaluated vacancies move to the new version and get a new score |
| `GET /api/criteria/versions`, `GET /api/criteria/reevaluation` | every version, newest first; how many vacancies a save would send back |
| `GET /api/title-rules/audit`, `POST /api/title-rules/preview` | the audit of the title rules on the stored titles, as `title_rules_audit`; how many stored titles rules not saved yet would let through and drop that the saved ones do not |
| `GET /api/rule-proposals?status=`, `POST /api/rule-proposals/{id}/decision` | the agent's proposals to change the rules, newest first, as `rule_proposals_list` (`status` repeated keeps those, `previous` names the rejected one a proposal repeats); the user's answer from the UI, `{"decision": "accepted"}` or `{"decision": "rejected", "reason": "…"}`, as `rule_proposal_decide` with `decidedVia: ui`: `400` for a rejection without a reason, `404` for an unknown proposal, `409` when it was answered already |
| `GET /api/onboarding/countries` | the country presets Onboarding offers, by code: zone, currency, languages and the words it proposes; works without settings |
| `GET /api/onboarding`, `POST /api/onboarding` | `{needed, vacancies}`: whether the database has no settings yet and how many vacancies it holds. `POST` writes the first configuration in one call: `{language, zone, countries[], keywords[], titleRules{pass, fail}, criteria, sources[{id, enabled}], schedule{enabled}}`. Every part is checked before the first write (`400` names it in `part`); then the countries (places), the sources (keywords; a site of the whole world gets a location per country; limits stay), the criteria (a new version that sends back the vacancies of the last 60 days, none when equal to the active ones) and the settings last, with the defaults. `409` when settings exist already. A call broken off before the settings can be repeated |
| `GET /api/settings`, `PUT /api/settings` | title filter words, company suffixes, re-evaluation age, collection schedule, the threshold and words of the duplicates (`dedupThreshold`, `dedupLevelWords`, `dedupReferenceLabels`), the main language (`language`: `en`, `ru` or `de`); `PUT` takes every field but these four: without `dedupThreshold` it saves 0.9, without either list or `language` it keeps the stored one; another language code is refused with 400 |
| `GET /api/model/settings`, `PUT /api/model/settings` | settings of the AI of this machine: `provider` (`anthropic`), `mode` `auto` with a `tier` (`economy`, `balanced`, `quality`) or `manual` with `smallModel` and `largeModel`, `briefs`, `translate`, `cvAdvice` (whether the text of the CV may go to the provider for recommendations), `limits` (`vacanciesPerStage` 1–1000, `costUsd` 0–1000); `auto` / `balanced` until saved. `PUT` takes every field and the `version` read (`null` before the first save), 409 on another one; a wrong combination of `mode`, `tier` and models is refused with 400. Neither export nor import carries them |
| `GET /api/model/key`, `PUT /api/model/key`, `DELETE /api/model/key`, `POST /api/model/key/check` | the key of the AI provider: answers only `set`, the last 4 characters (`hint`), `savedAt` and the outcome of the last check, never the key. `PUT {key}` saves it without calling the provider (20–300 printable ASCII characters without spaces, else 400 without the value). The check asks the provider for its list of models, which spends no tokens (`400` when the provider refuses the key, `503` when it cannot be reached). The key stays on this machine: no export, import or `backup.sh` touches it |
| `GET /api/model/choices`, `GET /api/model/usage?days=` | what the form of Settings → AI needs, without a call to the provider: the models of each tier, every known or available model with its price and the estimate per step; the spend of the built-in evaluation and the CV recommendations over the last `days` (1–366, 30 by default), runs without a known price counted apart |
| `GET /api/sources`, `PUT /api/sources/{id}`, `DELETE /api/sources/{id}?version=` | a source: on or off, `keywords[]`, `locations[]` (`{query, placeId}`) and limits; the collector searches each keyword in each location, or each keyword alone without locations, and `pagesPerQuery` holds for each such search. Reading adds `adapter` (whether the server can read the site), its badge, `countries[]` (ISO codes of the countries the site covers; empty for a site of the whole world), the requests spent today and when it may run next; while a cooldown after blocks holds it, the blocks in a row (`blockedInARow`) and the search page of the last one (`blockedSearchPage`, `null` when it was not a search or is not known). A source without an adapter cannot be changed (`400`), only removed: `DELETE` with the `version` read forgets its config and answers `204`, `409` when the server has its adapter, a collect run of it is going or the version is another one, `404` for an unknown source; its vacancies stay. A location sent with a `placeId` and no `query` gets the name of the place (a country's in English) as its query, once: renaming or merging the place moves only `placeId`, so the site gets the same search. An unknown new `placeId` is `400`, and so is a new location the site cannot search in, with the site's reason; a location saved before stays |
| `POST /api/sources/{id}/reset-limits` | resets the limits of a source by hand: its requests of today go back to 0, and the interval and the cooldown after blocks count only from its next attempt; answers the source. `400` for an unknown source or one without an adapter, `409` with `runIds` while a collection runs |
| `GET /api/places`, `GET /api/places/unresolved` | the tree of places, flat, each with its spellings, what holds it (`heldBy`: `vacancies`, `spellings`, `places` in it, the `sources` whose locations it is) and, for a country, where the file of its towns stands (`towns`: `ready` with `at` and `count`, `loading`, or `failed` with `reason`); the spellings the agent was unsure about or found ambiguous (those still waiting for evaluation are not listed) |
| `GET /api/places/search?q=&kinds=` | places by the beginning of any of their names, case and diacritics aside: the stored ones (`known`, with the other name that `matched`) and the countries, regions and cities the server knows beyond them (`found`: `kind` `country`, `region`, `city` or `city_and_region`, `name`, `code`, `matched`, where it stands, the `path` that stores it and what it `adds` above), at most 8 and how many `more`; `kinds` (`country,region` or `city`) limits them to where a new place can stand |
| `POST /api/places` | the place a path names, `{"path": [{"id": "…"}, {"kind": "city", "name": "Baar"}]}`: the stored one, or a new one made by the user with the missing places above it; a wrong path `400` |
| `POST /api/places/resolve`, `DELETE /api/place-aliases/{key}` | marks a spelling with places (`{key, paths}`) or as remote work (`{key, remote: true}`), and its vacancies get the places at once; takes the marking off, so the spelling waits for evaluation again: the next filter batch marks it |
| `PATCH /api/places/{id}`, `POST /api/places/{id}/merge` | renames or moves a place, or says it differs from the one it looks like (`distinct`), with the `version` read (`409` when it changed or the name is taken); a city and the region of its name are renamed together; a code is never changed. Merges another place into it, `{"placeId": "…"}` |
| `DELETE /api/places/{id}?version=`, `POST /api/places/{id}/towns` | deletes a place nothing holds (`204`; `409` saying what holds it, or when it changed), a city with the region of its name, a country with the file of its towns; downloads the file of a country's towns again (`202`; `409` while it downloads) |
| `GET /api/applications`, `POST /api/applications`, `PATCH /api/applications/{id}` | applications, newest first, each with its `status`, timeline (`events` `{at, status, note}`, a note alone has no status), `channel`, `salary`, paths and `version`; registering one sent outside the pipeline (`company`, `role`, `link`, `appliedAt`, `channel`, `salary`, `notePath`, `files`): 201 with the new one, or 200 with the stored one of the same link or the same company, role and day, unchanged; a change with the `version` read (409 when it changed): an `event` `{at, status, note}` (`at` today when absent), `appliedAt`, `channel`, `salary` (an empty string erases them), `notePath`, `files`; an absent field stays, new paths of an application of the pipeline move the preparation of its vacancy too |
| `GET /api/cv`, `POST /api/cv`, `DELETE /api/cv?version=` | your CV: `cv` (`null` without one) with its file, the findings of the checks and the general recommendations, and `advice` (whether the model can be asked, and why not: `key_missing`, `advice_off`, `no_text`). `POST` takes `multipart/form-data` with `file` and the `version` read (none for the first upload) and answers the same; `400` for a file over 5 MB, not a PDF or .docx, locked with a password, over 10 pages or unreadable, `409` when the CV changed since it was read |
| `GET /api/cv/text`, `GET /api/cv/file` | the text as the parser read it; the file as uploaded (a PDF inline, a .docx as a download) |
| `POST /api/cv/review` | asks the model for the general recommendations again: `202` with the run id, the call goes on in the background; `409` while one goes |
| `GET /api/vacancies/{id}/cv-fit`, `POST /api/vacancies/{id}/cv-fit` | the CV against a vacancy: the words found and missing, language and headline, the stored recommendations for it; `POST` asks the model for them (`202`), only for a vacancy in Prepare |
| `GET /api/export?scope=config` | the configuration as a zip in the preset format (`manifest.json` and one `.jsonl` per collection); `400` for a scope other than `config` and `full`, `409` while the database has no settings |
| `GET /api/export?scope=full` | the whole database as a zip, `manifest.json` last; works on an empty database |
| `POST /api/import/preview` | body an exported zip (`application/zip`): `{scope, schemaVersion, exportedAt, collections: [{collection, archive, stored}], reevaluation}`, nothing written; `reevaluation` counts the evaluated vacancies a `config` import sends back to the checks by the archive's criteria and `reevaluateDays` (0 when its rules are the active ones, and for `full`); `400` for an archive the import would refuse |
| `POST /api/import` | body an exported zip: a `full` archive replaces the database, a `config` one the configuration; `{scope, schemaVersion, written}`; `400` for an invalid archive, `409` while a collection runs (`full`) |

`settings`, `sources` and `companies` carry a `version`. A `PUT` sends back the version it read; when someone saved in between, the server answers `409` and the UI reads again.

A source whose previous run started less than `limits.minIntervalMinutes` ago (default 60) is skipped: its run is recorded as `failed` with the mark `skipped` and sends no request to the site. Failed, interrupted and dry runs count too, so neither repeated clicks nor a server restarting in a loop flood a job site. Set the interval to `0` to turn the check off. A run less than 30 seconds short of the interval is allowed, so a schedule firing exactly once per interval is not skipped every other time.

A source that blocked its last attempt cools down before it is asked again: 6 hours after one block, 12 after two in a row, 24 after three, 48 after four or more, counted from the end of the last blocked run. An attempt is a collect run that sent requests; any answer other than a block ends the streak, a skipped run or one that failed before its first request does not. A `Retry-After` of the blocking answer lengthens the pause, up to 7 days after the block, and never shortens it. The cooldown holds together with the interval, even at `0`, and nothing gets around it: neither a run by hand, nor a dry run, nor the schedule. `GET /api/sources` gives `nextRunReason` (`interval` or `blocked`) and `blockedInARow` next to `nextRunAt`; the `source_blocked` attention item gives `coolingUntil`.

A run whose searches all came back without a card while the source's last two complete searches found some gets the mark `empty` and the `source_empty` attention item: an answer the adapter no longer reads looks the same as no vacancies. The run ends ok but does not count as a complete search, so the next one still looks back to the last search that found cards.

Collections also start on their own when the `JOBS_SCHEDULE_ENABLED` environment variable (`jobs.schedule.enabled`) is `true`, as `docker-compose.yml` sets it, and `settings.schedule.enabled` is on:

- on the schedule's `cron`, a Spring cron expression with six fields, seconds first, in the time zone `schedule.zone` (`0 0 7 * * *` is every day at 07:00). Settings → Schedule builds it for every day, Monday to Friday or every 1–12 hours and takes any other cron as written. Every instance checks it once a minute; one of them collects, the others see its runs and start nothing;
- on startup, when the last collection that collected started more than a day ago. A database that never collected waits for the schedule or the user.

Without the variable the server collects only on request, so tests and `mvn spring-boot:run` never send requests to job sites on their own. Settings stored before the schedule existed read it as switched off.

The same `schedule.zone` sets the days of the whole pipeline, whether the schedule is on or not: the daily request budget, the periods of the stats and the Digest, the dates of company briefs and applications, the age of vacancies sent back after a change of the criteria. Without settings it is `Europe/Zurich`. A change applies at once; a run already going keeps the budget day it started with, and the day of the new zone starts its own budget.

Each collection also checks the vacancies that wait for the user (`new`, `shortlisted`, `preparing`, `prepared`) and that its searches did not return: those the site no longer has become `closed` (counter `closed` of the run). It asks about at most `limits.textsPerRun` of them per run, seen longest ago first, and marks the run `limit` when more wait; one still open counts as seen. A vacancy whose text the site no longer gives is closed too.

### MCP

The agent evaluates vacancies through MCP tools at `/mcp` (Streamable HTTP without server sessions, so the calls of one agent may reach any instance). The server's `instructions` describe the order of work. Connect Claude Code with a `.mcp.json`:

```json
{"mcpServers": {"jobs": {"type": "http", "url": "http://localhost:8731/mcp"}}}
```

| Tools | Do |
|---|---|
| `collect_run`, `runs_last` | start a collection; the latest runs of the journal |
| `evaluation_guide`, `evaluation_next_batch`, `evaluation_submit_filter`, `evaluation_submit_rating` | how to judge in a stage (`filter` or `rating`), read once before its first batch; leased batches of vacancies with their texts and criteria (fewer when the texts are long); verdicts of the hard rules and ratings. The agent marks pluses and minuses, the server scores them by their weights (0–100) and puts the vacancy in a band; what the text leaves unclear becomes a mark of a hard rule, or `other` in the agent's words (at most 30 characters, shown as a badge), and does not change the score. Its answer and those of `vacancies_search`, `vacancy_get`, `company_get` and `review_get` carry `language`, the user's main language (`en`, `ru` or `de`) the agent writes its own texts and translations in; quotes stay in the language of the vacancy. A rejection quotes the vacancy word for word, from the text, role, city or company; the rating may still reject a vacancy on a hard rule instead of rating it. `evaluation_next_batch` takes the agent's `model`, which the run of the stage records (`runs_last`, `GET /api/runs`). A filter batch also carries up to 10 spellings of places waiting for the agent, with the known places to pick from; the agent answers them in `places` of `evaluation_submit_filter` (a known place, a path from the country down, remote, unsure or ambiguous), and `vacancies_search` counts them in `placesWaiting`, leased ones included. Once no vacancy of a batch waits for a verdict, the places it still holds and the call did not answer are free at once and named in `unanswered`; a refused `evaluation_submit_filter` call stays, in English, in `errors` of the `filter` run |
| `criteria_get` | the active criteria, read only |
| `vacancies_search`, `vacancy_get`, `review_get` | vacancies without text, one with everything, the review by band with scores, the reject reasons and the frequent texts of `other` marks |
| `vacancy_set_status`, `vacancy_add_decision` | the user's decisions and notes said in the chat |
| `vacancy_merge`, `vacancy_split` | merge two vacancies the user calls one, split a merged one off, only on the user's word |
| `place_merge` | merge two places the user calls one: spellings, vacancies, the source locations and the places inside move to the place kept; only on the user's word, not for countries or places of different kinds |
| `duplicates_list` | the pairs of the journal of duplicates by their latest decision, with signals and both vacancies in short, read only; `vacancy_get` gives the group of a vacancy |
| `title_rules_audit` | what the title rules do to the stored titles: per pass word the titles it lets through, those no other pass word would, and how their vacancies ended; per fail word the titles it drops and those only it drops; the titles only fail words drop. Read only |
| `rule_proposals_list`, `rule_proposal_create`, `rule_proposal_decide` | the agent's proposals to change one rule of the criteria or the title rules from the statistics, with the user's answers; a change is structured (target, op, key, the rule before and after) and an accepted one is saved as the user's edit would be: new criteria version with reevaluation, or the title rules in the settings. The server refuses a repeat while one of the same change waits, and after a rejection until the evidence has doubled; when the rules hold the change already, a yes accepts it with `alreadyInPlace` and writes nothing; a change whose rule changed otherwise is `outdated` and applies nothing. Only the user's explicit yes accepts |
| `cv_get`, `cv_guide`, `cv_submit_review`, `cv_fit_get`, `cv_submit_fit` | the CV the user uploaded, with its text, findings and general recommendations; the guide to recommendations (`review` or `fit`); storing the agent's general recommendations; the findings and recommendations for a vacancy of Prepare; storing those. The server checks what the agent submits as it checks its own model and refuses the whole call with each faulty item. There is no tool to upload a CV |
| `vacancy_save_translation` | the translation of a vacancy's text into `targetLanguage` (`en`, `ru` or `de`, required), one call per vacancy; equal `sourceLanguage` and `targetLanguage` without a text for a text already in that language. A rating batch shows `translation: {sourceLanguage, targetLanguage}` without the text on a vacancy that has one, so it is not translated again |
| `company_get`, `company_save_brief`, `company_set_reapply_after` | a company with its briefs and `logo: stored` when the server holds its logo; the brief with red flags, rating and interview style; the wait before applying again |
| `company_logos_missing`, `company_save_logo` | for the logo agent: up to 20 companies whose logo the server could not get itself (no logo, no link refused for good, no posting that showed one); the official site (`website`) the agent found, whose home page the server reads for its icon, and a square picture (`logoUrl`) when a search result showed one, answered with `logo: stored` or `logoRefused` and the reasons, or `notFound: true` when it found neither, and the company is not listed again |
| `applications_list`, `application_register`, `application_update` | applications with their status, timeline, channel, salary and paths; registering one sent outside the pipeline (a repeat answers the stored one, unchanged, with `alreadyRegistered`); recording an event (`interview`, `offer`, `rejected`, `withdrawn`, `no_response` or a note) and changing `appliedAt`, `channel`, `salary` and the paths, which for an application of the pipeline move the preparation of its vacancy too; blank values keep the stored ones and the server tries again when another write came first |

The evaluation suits subagents: one for the hard rules on a small model, one for the rating with web search. Give each agent the exact tool names it needs in its `tools` field, for example `mcp__jobs__evaluation_next_batch, mcp__jobs__evaluation_submit_filter`; `mcp__jobs__*` would hand it every tool of the server. Several agents may work a stage at once: a batch is leased to one of them.

A tool that fails answers an error result with the reason. Criteria, settings, sources and a company's aliases, block, watch and target have no tools: the user changes them in the UI. The one way round it is a proposal the user accepted in the chat.

There is no authentication. Instead, a request that carries an `Origin` header is refused with `403` unless the origin is the server's own on `localhost`, `127.0.0.1` or `[::1]`: a page of another site open in the browser cannot call the API. Requests without `Origin` (curl, the agent) pass. If you open the server by another name, list that origin in `JOBS_WEB_ALLOWED_ORIGINS`; to reach it from another machine at all, also set `SERVER_ADDRESS` (and publish the port beyond localhost), knowing that anyone on that network can then use it. That includes the settings of the AI and the play button of the built-in evaluation: anyone on that network can start a run that spends money on your key, up to the money limit of a run, and read your CV with your name, contacts and work history (`GET /api/cv`, `/api/cv/text`, `/api/cv/file`). A key entered from another machine travels over plain HTTP: enter the key of the AI provider only on the machine itself.

### The /jobs skill

`claude/` holds a Claude Code skill that drives the server through the MCP tools above, and the three subagents it starts (`jobs-filter`, `jobs-rating`, `jobs-logos`). The server does not read it; it lies here so that it can be installed next to the `.mcp.json` from [MCP](#mcp), which it needs.

| Command | Does |
|---|---|
| `/jobs collect` | starts a collection, waits for it, finds missing company logos (`jobs-logos`) and reports per source |
| `/jobs evaluate` | the hard rules (`jobs-filter`), the rating with company briefs and translations (`jobs-rating`), then the review by band and proposals to change rules; no request to a job site |
| `/jobs run` | `/jobs collect`, then `/jobs evaluate` |
| `/jobs logos` | only the missing company logos |
| `/jobs prepare [vacancy]` | checks the uploaded CV against a shortlisted vacancy, like the Prepare screen; "I sent it" sets `applied` |
| `/jobs status [folder]` | the applications with their next step, those due a follow-up (with a draft letter) or without an answer, and a check against the application notes of a folder |
| no command | events of an application in your words (interview, rejection, offer, withdrawn, follow-up sent) and registering one sent outside the pipeline |

Install the skill for all your projects (the project you run it in still needs the `.mcp.json`, or add the `jobs` server in your user scope):

```sh
mkdir -p ~/.claude/skills ~/.claude/agents
ln -sfn "$PWD/claude/skills/jobs" ~/.claude/skills/jobs
ln -sf "$PWD"/claude/agents/jobs-*.md ~/.claude/agents/
```

or copy it into one project, which also needs the `.mcp.json`:

```sh
mkdir -p <project>/.claude/skills <project>/.claude/agents
rm -rf <project>/.claude/skills/jobs
cp -R claude/skills/jobs <project>/.claude/skills/jobs
cp claude/agents/jobs-*.md <project>/.claude/agents/
```

On Windows, in PowerShell (a copy for all your projects; `<project>\.claude` instead of `$HOME\.claude` for one):

```powershell
New-Item -ItemType Directory -Force "$HOME\.claude\skills", "$HOME\.claude\agents" | Out-Null
Remove-Item -Recurse -Force "$HOME\.claude\skills\jobs" -ErrorAction SilentlyContinue
Copy-Item -Recurse claude\skills\jobs "$HOME\.claude\skills\jobs"
Copy-Item claude\agents\jobs-*.md "$HOME\.claude\agents\"
```

Run the commands from the repository root. A symlink follows the checkout (the newest version, see [Update](#update)); a copy has to be made again.

The MCP server must be named `jobs`: the subagents list their tools as `mcp__jobs__…`. The links to the UI in the skill's answers use the address of that server in the project's `.mcp.json` without `/mcp`, and `http://localhost:8731` when the project has no such file.

The skill reads a few keys of `.config/jobs-crawler/profile.yaml` in your home folder, all optional: `applications`, the folder of application notes `/jobs status` checks (or name it in the command); `style`, the style rules of a follow-up letter (`style.skill`, a skill to load, and `style.rules`, a file, with `style.section` for one section of it; no key: none). Without them the commands work and skip that part. What a follow-up letter says about you comes only from the CV you uploaded on Prepare.

An application note is a Markdown file named like its company folder: `<folder>/<Company>/<Company>.md`, and `<folder>/<Company>/<Position>/<Company>.md` for a further application to the same company; other files of the folder are not read. `/jobs status` takes `company`, `role`, `link`, `applied` (the date sent; a note without it is skipped), `channel` and `salary` from the frontmatter and the link to the vacancy in the UI from the text. An event you tell the skill adds a line under the heading `## Timeline`, or under the heading the note already has for it, and a changed status updates the free text `status` of the frontmatter. Nothing else in a note is changed.


## Develop

Requirements: Java 25, Maven 3.9+, Node 26, Docker (MongoDB for the local server).

Maven runs with the project settings in `.mvn/settings.xml` (Maven Central only), so a machine-wide `~/.m2/settings.xml` with company mirrors does not affect the build. Run `mvn` from the repository root.

Code style, including the nullness rules the build enforces: [CONTRIBUTING.md](CONTRIBUTING.md).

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

### Test stand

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

## Structure

Hexagonal, one Maven module:

| Package | Contents |
|---|---|
| `domain` | model and rules, plain Java |
| `application` | use cases and ports (`port.in`, `port.out`), plain Java |
| `adapter.in.rest` | REST API for the UI |
| `adapter.in.mcp` | MCP tools for the agent |
| `adapter.in.scheduler` | scheduled runs |
| `adapter.in.startup` | work done on every start: the schema steps, loading the preset, closing interrupted runs |
| `adapter.out.mongo` | the stored documents (`*Document`); its parts `repository` (the repositories and stores of the outbound ports), `lock` (ShedLock locks), `schema` (schema version, steps on raw documents, indexes) and `archive` (export and import files) |
| `adapter.out.model` | calls to the model provider; `anthropic/` |
| `adapter.out.cv` | reading a CV file: PDF and .docx |
| `adapter.out.onboarding` | the country presets of Onboarding, read from `src/main/resources/countries/` at start |
| `adapter.out.source` | one adapter per job site |
| `wiring` | the beans of the use cases, one configuration per resource (`CollectUseCaseConfiguration`…) |

`domain`, `application`, `port.in`, `port.out`, `rest` and `mcp` split into one package per resource, with the same names in each layer:

| Resource | What |
|---|---|
| `collect` | the collection from the sources: searches, texts, pauses, the request budget |
| `evaluation` | the filter and rating stages and the criteria they read |
| `vacancy` | a vacancy, its decisions, notes, translation and search |
| `company` | companies, their briefs, blocks and watches |
| `config` | settings, the sources' settings, the preset, the export and the import, the audit of the title rules |
| `run` | the run journal |
| `review` | the Review lists |
| `pipeline` | the stage strip and the statistics of the Digest |
| `tracker` | applications |
| `duplicate` | duplicate vacancies, their merge and the journal of decisions |
| `proposal` | the agent's proposals to change the criteria or the title rules, the user's answers and applying an accepted one |
| `onboarding` | the first configuration of a database without settings: country, sources, criteria and settings in one call |
| `place` | places (country, region, city, district), the spellings of the sites that name them, their marking (by the filter agent in its batches, or by the user), merge and delete; what the server knows of places (regions of Unicode CLDR, cities of GeoNames) and the files of the towns of the stored countries |
| `model` | the provider, its key, the AI settings, the price table and the choice of model, the count of tokens |
| `cv` | the one CV, its parsing, its checks without a model and the recommendations to it |
| `shared` | what several resources of the layer use |

A resource that outgrows one package splits into sub-packages named after its parts (`adapter.in.rest.config.source`, `domain.cv.advice`); the packages of a layer have no cycles.

The beans of the use cases are declared per resource as well (`CollectUseCaseConfiguration`…), in `wiring`.

### Changing the stored documents

A field that a stored document may lack and that reads with a default needs nothing more. When old documents cannot be read otherwise, the change is a schema step: a new `SchemaStep` at the end of `SchemaSteps` with the next number, `SchemaSteps.LATEST` moved to it, and the change itself behind a port (raw documents in `adapter.out.mongo.schema`, domain rules through a use case). A step must be safe to run again: one interrupted halfway runs again on the next start. On every start, before the indexes and before the web server takes requests, the server runs the steps the database has not gone through (`schema` collection, `{_id: "schema", schemaVersion: 9}`; a database without it goes through all), one instance under the lock `schema` while the others wait. A database newer than the server stops the start. Exports carry the database's number in `schemaVersion`; an archive newer than the server is refused.

### Adding a site

A job site is one adapter and nothing else:

1. A package `adapter/out/source/<site>/` with a `package-info.java` marked `@NullMarked` and a Spring `@Component` that implements `VacancySource`: its `id()`, its `badge()` (name, letter and colour in the UI), its `countries()`, optionally its `termsUrl()` (the page of the site's terms of use, linked on page 7 of Onboarding; declared only once the owner has read the terms at that address, empty by default), its `defaultConfig()` (switched off, the limits the site tolerates, no keywords: what to search is the user's choice), `search`, `fetchText` and `isOpen`. Facts the site gives with the search card (salary, language, workplace, employment type) go into the card's `Attrs`; facts it gives only with the text come back with the text in `PostingText` and fill the vacancy's empty facts, never replacing the card's. Each call is one request; pauses, retries, budgets and the order of work are the collector's. The client does not follow redirects (`spring.http.clients.redirects: dont-follow` in `application.yaml`): a 3xx reaches the adapter as it is, and the adapter maps it by its code and `Location` itself, never asking that address. When the site has no text of a posting, only a link to the employer's page, `fetchText` may read that page through the shared `EmployerPage` (one more request, to another host; whatever fails there is a `SourceException`, never a block of the source). Map the site's refusal (429, 403, a captcha page) to `SourceBlockedException`, with the moment its `Retry-After` names (`RetryAfter.of`), a 5xx or a timeout to `SourceUnavailableException`, a taken down vacancy to `VacancyNotFoundException` in `fetchText` and `false` in `isOpen`. When the site searches only some kinds of location (its provinces, say), `locationRefusal(location)` returns why it cannot search in the others, as a `Message` whose key is in the three `messages*.properties` (empty by default, for a site that takes any location): Settings → Sources refuses such a new location, and a collection skips its searches, writes the reason to the run's errors and spends no request on them. `search` gets the period the search looks back over (from the start of the source's last complete search, a day to 30 days, a week before the first); a site that lists every open posting ignores it. An answer to the first page that is not a search result the adapter knows (another layout, a body without the field that tells an empty result, not a list) is a `SourceException`, not an empty page: the contract test checks it. When the site's answer does not tell whether a posting is open, `isOpen` throws `SourceException` rather than guess: the vacancy is not closed.
2. Its test in the same package of `src/test` extends `VacancySourceContract` and answers its `given…` methods with made-up responses that keep the structure of the site's answers, in `src/test/resources/<site>/` (what each file stands for is in its `SOURCES.md`) (`MockRestServiceServer`, no network). The contract checks the default config, the cards of a search, the text, a taken down vacancy, a block and the `Accept` and `User-Agent` sent (recorded by `SentRequests` on the adapter's `RestClient.Builder`); the test adds what is particular to the site.

On the next start the server stores the default config and the source shows up in Settings → Sources switched off; the user adds keywords and locations and switches it on. No other code changes: the collector, the REST API and the UI find adapters through the beans.

`ArchitectureTest` keeps `domain` and `application` free of Spring and MongoDB, checks the layer dependencies, that the resources of a layer have no cycles, that the parts of the Mongo adapter depend one way and nothing else uses them, and that every class of that adapter lies in the part of its kind, that inbound adapters have no public nested types and that beans keep no state: instances can share one database (see `CONTRIBUTING.md`).

The UI (`ui/`) is Angular with Tailwind; the built files are served by the same server. Every screen but Digest has the strip of the five stages on top (from `GET /api/pipeline`, with the play buttons of Collect and of the built-in evaluation on Evaluate); the rail links Digest, Companies and Settings. The screens:

- **Digest**: the five stages large, what needs attention, the funnel of all time, why you reject and the sources of today.
- **Collect**: **Runs** (every start of the collector with its runs by source, *Collect now* for one source or dry), **Raw vacancies** (every card with its status and the title word that filtered it, segments, source, search) and **Duplicates** (the latest decision on every pair, with Compare, Merge, Not a duplicate and Split).
- **Evaluate**: **Filtered** by rule, **Rated** by band, **To evaluate** (what waits for the filter or the rating, and what the built-in evaluation skipped) and **Runs** of the agent and of the built-in evaluation.
- **Review**: the new vacancies by band, the watch list, the possible duplicates and what you rejected in the last 30 days; shortlist, reject with a reason, watch, undo.
- **Prepare**: your CV (upload, its checks and recommendations) and what waits to be sent; a vacancy shows how the CV meets it, and Mark applied sends it to Applied.
- **Applied**: the applications in segments (Open, Follow up, Closed, All) with their events, follow-ups and files; one sent outside the pipeline is registered there.
- **Vacancy** (one vacancy with its text, evaluation, history and similar postings) and **Companies** (briefs, blocks, watches, aliases and merges).
- **Settings**: **Proposals** (the agent's proposals to change the rules, accepted or rejected there), **Criteria**, **Sources** (a card per source: switch, keywords, locations, limits, saved on its own), **Title filter** with its audit, **Schedule**, **Places** (the places that look like another one, the spellings the agent could not mark, and all places by country with the file of each country's towns and the spellings of each place; a place is added from what the server knows, renamed, moved, merged and deleted there, and the count on the Settings icon of the rail says how many wait), **Export / import** (downloads of the configuration and of the whole database; a file chosen there is checked and counted against the database, and imported after a question), **AI** (provider, key, models, limits, spend) and **Language**.
- **Onboarding**: ten pages for the first configuration, shown instead of the app while the database has no settings.

Shared widgets live in `ui/src/app/shared/`, one folder and test each (`design/RULES.md`); they take their data through inputs and import neither `@angular/common/http` nor `@angular/router` (ESLint). The rail and the stage strip, which link to routes, live in `ui/src/app/shell/`. The server answers the UI's `index.html` for UI addresses such as `/collect/runs`, so a reload stays on the page. Under `npm start` the dev server proxies `/api` keeping the `Host` header, so the origin check passes without `JOBS_WEB_ALLOWED_ORIGINS`.

## License

Apache-2.0: see `LICENSE` and `NOTICE`. The places data and the fonts keep their own licences, named in `NOTICE`.
