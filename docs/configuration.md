# Configuration

What the server reads at start, what it stores and what it asks other hosts for.

## Ports and health

Opens on <http://localhost:8731>. Both ports (`8731` app, `27731` MongoDB; inside the compose network MongoDB stays on `27017`) are bound to localhost only. The server itself listens on `127.0.0.1` (`server.address`), so a jar started from the IDE is not reachable from the network either; the container sets `SERVER_ADDRESS=0.0.0.0` behind its localhost-only port.

`GET /actuator/health` answers `UP` with the one component `mongo` while MongoDB answers a ping, and `503` `DOWN` when it does not; the `healthcheck` of `app` in `docker-compose.yml` calls it, so `docker compose ps` shows `healthy`. No other actuator endpoint is exposed. Without MongoDB at start the server stops after 30 seconds and compose restarts it; when MongoDB goes away while it runs, the REST API answers `500` until it is back. At the end of each run of a source the log has one `INFO` line with its status, counters and marks.

## A copy that is already there

Compose names a project after its folder, and the containers, the database (`<folder>_mongo-data`) and the [master key](#master-key) (`<folder>_app-secrets`) after the project. Two clones in folders of the same name are therefore one project, wherever they lie: `docker compose up` in the second one asks nothing, replaces the app of the first and opens its database. That is why the [installation](../README.md#install) looks for the database `jobs-crawler_mongo-data` first and starts nothing when it finds one. `docker compose ls -a` shows the folder of the copy it belongs to.

- **It is the folder you are in,** for example after a start that failed: run `docker compose up -d --build`. If the copy already holds your data, this is an update: take a [backup](#backup-and-restore) first.
- **It is another folder:** delete the new clone and use the copy you have; to bring it to the newest version, [update](#update) it in its own folder. Do not run `docker compose down` in the new clone: it stops the copy you have, and with `-v` it deletes its database and master key.
- **No folder is shown:** only the data of a removed copy is left. `docker compose up -d --build` in the new clone goes on with that data.

For the same reason a copy whose folder you rename starts empty, or fails on the ports while the containers of the old name still run. Its data is still there under the old name: give the folder that name back.

### Two copies side by side

Give the second clone a folder of another name (small letters, digits, `-` and `_`) and ports of its own:

```sh
git clone https://github.com/akolpako/jobs-crawler.git jobs-second
cd jobs-second
git checkout "$(git tag --sort=-v:refname | head -n 1)"
```

Before the first start put a `docker-compose.override.yml` into that folder. `!override` needs Compose 2.24.4 or newer; without it both copies ask for the same ports.

```yaml
services:
  mongo:
    ports: !override
      - "127.0.0.1:27732:27017"
  app:
    ports: !override
      - "127.0.0.1:8732:8731"
```

Then `docker compose up -d --build` starts it on <http://localhost:8732>, with a database and a master key of its own. The file stays through updates, and `scripts/backup.sh` and `scripts/restore.sh` work on the copy in whose folder you run them. An agent reaches the second copy at `http://localhost:8732/mcp`. Each copy collects on its own schedule.

## Another host name

The server answers only under `localhost`, `127.0.0.1` and `[::1]`, on any port. A request to any other host name gets `403`, the interface, the API and `/mcp` alike, so a site whose name is made to point at your machine reads nothing. To open the app under a name of your own, list the whole address, scheme and port included, several separated by commas. With Docker it is a line in `.env` next to `docker-compose.yml`, applied by `docker compose up -d`; a server started from the jar takes the environment variable `JOBS_WEB_ALLOWED_ORIGINS`:

```sh
JOBS_WEB_ALLOWED_ORIGINS=http://jobs.home.lan:8731,https://jobs.example.com
```

List the address the browser shows. Behind a proxy that adds HTTPS that is the proxy's address, and the proxy passes the `Host` header on; `X-Forwarded-Host` is not read. An entry that is not such an address stops the server at the start, and the log names it. The setting only allows a name and opens no port: the port stays on localhost, and there is no login ([SECURITY.md](../SECURITY.md)).

No site may show the app in a frame: every answer carries `X-Frame-Options: DENY` and `frame-ancestors 'none'`.

## Language

The interface speaks the main language of the settings: English, Russian or German (`language`: `en`, `ru`, `de`), English while there are no settings. It is chosen in Settings → Language and applies at once, without a reload; the server's refusals follow it too. Importing a configuration takes the language of the archive. Dates and numbers are written the way the language writes them. The texts of the interface live in `ui/src/app/i18n/` (`en.ts`, `ru.ts`, `de.ts`).

## Backup and restore

```sh
scripts/backup.sh ~/backups/jobs                # writes ~/backups/jobs/jobs-<date>-<time>.archive.gz
scripts/restore.sh <archive> jobs_copy          # the archive into database jobs_copy
```

`backup.sh` dumps the database `jobs` of the compose MongoDB (another one as the second argument) into one gzipped `mongodump` archive; `restore.sh` drops the collections the archive holds in the named database, and always its `schema` collection, so the schema number comes only from the archive (an archive without one goes through every schema step on the next start), and writes them back, renaming the database on the way, so a copy can be checked by a second server (`SPRING_MONGODB_URI=mongodb://localhost:27731/jobs_copy java -jar target/jobs-crawler.jar --server.port=8732`). Restoring into `jobs` asks first. Take a backup before rebuilding the app and before an upgrade that changes stored documents. The archive is a copy of the database for this server, not the export of the UI. It holds no key of an AI provider: `model_keys` stays out of the backup and keeps its value through a restore. The [file of the master key](#master-key) is not in it either. It does hold your CV and the recommendations on it (`cv`, `cv_files`, `cv_fits`): personal data, keep the archive to yourself.

## Master key

The key of the AI provider is stored in the database encrypted (AES-256-GCM, `model_keys.sealedKey`); its last four characters stay readable. The master key that encrypts it is in a file outside the database, which the server creates itself when it first stores such a key, readable only by the user it runs as. There is nothing to set up.

| Server | File |
|---|---|
| `docker compose` | `/secrets/master.key` on the volume `app-secrets` |
| a jar or `mvn spring-boot:run` | `~/.jobs-crawler/master.key` |

`JOBS_SECRETS_FILE` (`jobs.secrets.file`) names another file.

- **What it protects from:** a program that reads MongoDB through its port, and a copy of the database or of its volume, get no key. Whoever can read both the database and the file (root, whoever controls Docker, a full copy of the disk) reads the key, and whoever reaches the port of the server can spend money on it.
- **The file is lost or is another one:** the server starts, all other data is intact, and the key cannot be read: Settings → AI says so, and nothing runs on it. At its start the server writes one `WARN` line with the reason, the path and what to do; a file lost or replaced while it runs is reported at the next start. Enter the key again in Settings → AI. `docker compose down -v` deletes the file together with the database.
- **The file is damaged or cannot be read:** the server never changes an existing file, so a new key is refused until you put back a copy of the file, delete it or let the server read it. The log says which: with a key stored, the start writes the `WARN` above, and each refused key is logged as an error.
- **A new master key:** delete the file and enter the key of the provider again.
- **Several servers on one database** must read one file. A jar next to the container has a file of its own: a key entered in one counts as not entered in the other, until `JOBS_SECRETS_FILE` of both names the same file.

## Update

A version is a tag `vX.Y.Z`; `main` between two tags holds work that is not released yet. Install and update to the newest tag the same way: take a backup (see [Backup](configuration.md#backup-and-restore)), then

```sh
git fetch --tags
git checkout "$(git tag --sort=-v:refname | head -n 1)"
docker compose up -d --build
```

On start the server brings the database forward to its own schema, and an older server does not start on a newer database: a server from a tag can refuse a database that `main` has already moved on, and the way back is the backup. What each version changed, and what it asks of you: [CHANGELOG.md](../CHANGELOG.md).

## Preset, export and import

Loading a preset at start is a tool for tests, the test stand and a demo copy; its format may change between versions. To keep or move your own configuration use the export and import described below: an archive of an older version still imports.

On every start the server reads the preset directory named by the `JOBS_PRESET` environment variable (search queries, limits, title rules, criteria and companies) and adds what the database lacks: the settings when there are none, each source whose id is not stored, the criteria when no version is stored, and each company the database knows by none of its names or aliases. What the database has is never replaced. A source the preset lists is therefore added again on the next start, even after it was removed in Settings. Without the variable, or with it empty, nothing is loaded, and the first start of a new installation opens the onboarding in the UI, which asks for the settings, the sources and the criteria. A preset that cannot be read stops the server with a message naming the file and line. Settings without `language` are English.

A preset is for a copy brought up without hands. `docker compose` loads one only when `JOBS_PRESET_DIR` is set in `.env`; without it `JOBS_PRESET` is empty. To use a preset, copy [`presets/example`](../presets/example) outside the repository, edit it and point to it:

```sh
JOBS_PRESET_DIR="/path/to/my-preset"
```

Which sites the collector reads is the user's choice in Settings → Sources, not code. On every start, after the preset, and after the import of a `full` archive, the server stores a switched off config for each source adapter the database has none for, so a new adapter shows up in Settings on its own. A source that is switched off and works only in countries that are not among the places has no card there and is not in the source filter of Collect → Raw: add its country in Settings → Places. While no country is stored, every source shows. A config without an adapter (a preset naming a site this server cannot read) is shown read only and never collected: it gets no runs.

Changes to stored settings, sources, criteria and companies go through the UI: editing them in the preset has no effect once they are in the database. Adding a source or a company to the preset adds it on the next start. The format is described in [`presets/example/README.md`](../presets/example/README.md).

`GET /api/export?scope=config` downloads what the database holds in the same format, as a zip: the sources, the settings, the active criteria and the companies without their briefs. Unpacked, it is a preset; loaded into an empty database, it gives the same configuration.

`GET /api/export?scope=full` downloads the whole database as a zip in the same layout: every collection of data as its documents are stored (canonical Extended JSON, one per line, without `_class`), including all criteria versions, briefs, logos, runs, places and the journal of duplicates. The locks (`shedLock`), the `schema` document, the settings and key of the AI, your CV (`cv`, `cv_files`, `cv_fits`), the journal of model calls (`model_calls`, `model_answers`: short-lived diagnostics whose answers quote vacancies) and the time an agent last called the server (`agent_activity`) stay out; the schema number is the manifest's `schemaVersion`. An import keeps the AI settings and keys, the CV, the journal and the last call of an agent of this machine, and refuses an archive that carries one of these collections. Another copy therefore has no journal of the runs it imports: there the window of a run on Evaluate → Runs shows no attempts under its skipped vacancies and no Retries section. The archive is streamed as the collections are read, the manifest last, so a download cut off on the way has no manifest. It holds personal data: keep it out of the repository.

`POST /api/import/preview` and `POST /api/import` take such a zip as the `application/zip` body; the scope comes from its manifest. The preview reads and checks the whole archive and answers, for each collection of its scope, how many documents the archive holds and the database holds now, and for a `config` archive how many evaluated vacancies its criteria would send back to the checks (counted with the archive's `reevaluateDays`; none when its rules are those of the active version); it writes nothing, so the import sends the zip again. For both scopes it also answers which sites the import switches on and whether it leaves the schedule on: `switchedOnSources` holds the ids of the sources that are on in the archive and off or absent in the database now, ordered by id (a source that is on already is not in it, nor is one the server has no adapter for, which is never collected); `scheduleEnabled` is `settings.schedule.enabled` of the archive, `false` for a `full` archive without settings or without a schedule in them. With the schedule on the switched-on sites are collected with no press of a button, unless the server runs without `jobs.schedule.enabled`. Settings → Export / import in the UI does both, with a question before the import. A `full` archive replaces the whole database: with the `collect` lock held (`409` while a collection runs) its files go into collections of their own (`import_<collection>`) and are counted against the manifest, an archive of this server's schema gets the indexes there, and only then is each renamed over the stored collection; a collection of the export that the archive has no file for ends up empty. The schema number becomes the archive's, the schema steps from it run as at start, the collect runs the archive holds `running` are failed and the indexes are created. Then, as at start, each source the server has an adapter for and the archive holds no config of is added, switched off, with its default config; the counts of the preview and of the answer stay those of the archive. A `config` archive replaces the settings and the sources it holds (other sources stay), saves its criteria as a new version with reevaluation, as `PUT /api/criteria` does, and adds the companies the database knows by none of their names; vacancies and the rest stay. An archive that does not match its manifest, has files in folders or unpacks to more than 1 GB is refused with `400` before anything is replaced.

## Places data

The server knows the first-level regions of every country (ISO 3166-2) with their names from Unicode CLDR, release 49 (`src/main/resources/places/cldr/`, Unicode License V3 next to them), and the cities of the world from 5000 people up from GeoNames `cities5000` (`src/main/resources/places/geonames/`). For your countries, the countries of the sites that are switched on and of their locations, the server downloads the file of their towns from `https://download.geonames.org/export/dump/<country>.zip` (besides the job sites, employer pages, company logos and, with an API key, the AI provider, the only host it asks), keeps its populated places in MongoDB (`towns`, `town_files`) and downloads it again on the next place of the country after a failure or 90 days, or at start after an update of the server that reads more from the file. A place of your countries stored without a file, as when you switch on a site of its country later, gets the file at the next start or at the beginning of the next collection. For any other country, such as that of a vacancy abroad, the server downloads only on your word: when you add a place in it yourself (the onboarding, Settings → Places), on Download or Update in Settings → Places, or with [`POST /api/places/{id}/towns`](api.md). A file that is there already stays and is used, but is not downloaded again by itself. `jobs.places.towns` changes the address; the tests read saved files instead. A country added after Onboarding, in Settings → Places, gets its places and the file of its towns the same way, but not the rest of its preset (`src/main/resources/countries/`): add its company suffixes and the words of the duplicate check to the settings with `PUT /api/settings` (`companySuffixes`, `dedupLevelWords`, `dedupReferenceLabels`). GeoNames data is licensed under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/), by [GeoNames](https://www.geonames.org).

### How a spelling gets its place

The server compares a spelling of a site with the names of its directory, in every language and script it has them in, and gives it a place only when one of these rules holds. It compares the whole spelling; only a town followed by its region, its country or both is read by its parts. "Your countries" are the countries of the sites that are switched on and of their locations; the towns of other countries are not downloaded for this.

| Rule | The place | Example |
|---|---|---|
| a large city | a city of your countries with 100,000 people or more, when every other town of the name in them that has 5000 people or more is at least 50 times smaller | `Москва`, `8005 Zürich` |
| the only town | a smaller city from 5000 people up, when the towns of all your countries are downloaded, none of them has the same name, and no city abroad of the name is larger | `Luzern` |
| a region | a region without a city of its own name, when no city of your countries has the name | `Aargau` |
| a town with its country | what the rules above find in the named country alone: only its towns must be downloaded, and cities of the name abroad do not matter. The country is one of yours | `Baden, Switzerland`, `Basel, Basel, Switzerland` |
| a town with its region | the city of that region from 5000 people up, when every other town of the name there that has 5000 people or more is at least 50 times smaller. The towns need not be downloaded. The region is written exactly by one of its names, before the country or in brackets | `Buchs, Aargau, Switzerland`, `Одинцово (Московская область)` |

The place shows under the name the directory has for it: `Москва` is Moscow. Everything else waits for the evaluation, where the AI marks it, or for you: a name of several towns, a part of a city, several places in one spelling, words besides the name (`Zürich und Umgebung`), a short form of a region or country (`Olten, CH`), a named country that is not one of yours, and the only town of a name that a larger city abroad has too. A wrong place is worse than a spelling that waits.

The AI does not have to know the towns by heart: next to a spelling that may be one of several places it gets up to five of them from the directory, larger towns first and one town per region, with the region, the country and the population, and chooses by the vacancy. The downloaded towns count too, so a village is offered where its country's file is there; nothing is downloaded for this. It may name another place, or answer that the vacancy does not tell.

One mistake is possible: `Winterthur, Zurich, Switzerland` is read as the town Winterthur in the region of Zürich, also when a site means the two cities. Settings → Places corrects such a spelling.

New spellings are compared when a vacancy is collected; those that wait are compared again after every start, when the towns of a country are downloaded, and at the beginning of a collection. What the agent or you decided is never changed, and a spelling whose place you took off stays without one until the agent or you mark it: until then Settings → Places lists it under Unrecognised places, beside those the agent was unsure of or found ambiguous.

You can also decide that a spelling gets no place, because it names none (`Nice` cut out of `Nice to have`) or because its place does not matter to you: choose **No place** where you set the place of the spelling in Settings → Places, or send `POST /api/places/resolve` of the [REST API](api.md) with `noPlace: true`. Only you can, not the AI. Such a spelling waits for nobody any more, new vacancies with it included, until you set a place, choose Remote or take the decision off: Settings → Places lists such spellings under No place. Its vacancies keep the city the site wrote, but the evaluation does not see it, so a hard rule on the country goes by the text of the vacancy; the search for duplicates treats them as vacancies without a city.

### Places that look alike

A new place with a name like that of a stored one in its country, the same or a few letters apart, is marked as possibly the same, and Settings → Places offers to merge the two. Nothing is merged by itself.

Two towns the directory knows as different are not marked: `Urdorf` in Zürich and `Aadorf` in Thurgau, or `Buchs` in Aargau and `Buchs` in St. Gallen. The mark stays when they may be one town: the directory does not know a name in the region it stands in (a misspelt one, a town in a wrong region, a village while the towns of its country are not downloaded), or one of the two stands directly in its country and has the name of the other.

Marks made earlier are checked by the same rule after every start, when the towns of a country are downloaded, and at the beginning of a collection. A wrong one is taken off, or moved to another similar place that was there before. A place without a mark never gets one this way, so your "Different places" stays.

## Company logos

A posting keeps the employer's logo the site shows with it (`sources[].logoUrl`: LinkedIn and swissdevjobs in the search, jobs.ch, LinkedIn and Tecnoempleo in the text). After a collection that is not a dry run, the server downloads the logo once for each company that has none and has a vacancy whose text was taken, whatever became of that vacancy since. A card dropped by its title, filtered by the card check, waiting for its text or of a blocked company takes no text and so leads to no request; its company gets the logo after the collection that takes a text of it. A collection takes at most 20 pictures with a second between them, from the site's image store (`media.licdn.com`, `media.jobs.ch`, `static.swissdevjobs.ch`, and for Tecnoempleo the site's own `www.tecnoempleo.com/logotipos/`); the company whose text was taken last comes first, and the others wait for a later collection. These requests are for pictures, not for a source: they are counted neither in its `requestsPerDay` nor limited by its `textsPerRun`. With up to three redirects for each picture, a collection sends at most 80 requests for them. A company no posting gives a logo is listed by `company_logos_missing` for the logo agent of the `/jobs` skill, which finds the company's official site and passes it to `company_save_logo` (with a square picture only when a search result shows its direct address). The server tries that picture, then reads the home page itself, after redirects and up to 1 MB, for the icon its `<head>` declares (the largest `apple-touch-icon` or `apple-touch-icon-precomposed`, otherwise the largest `icon` with `sizes` of 32 pixels or more, never an SVG), and downloads it; when the page declares none, cannot be read or its icon is refused, `/apple-touch-icon.png` and then `/favicon.ico` at the root of the site: four requests a call at most, the page and the pictures behind the same checks (web addresses only, nothing on this machine or its network, three redirects). A link that does not answer in time or answers 408, 429 or 5xx is tried again at the next collection, three times in all; any other refusal is final. PNG, JPEG, GIF, WebP and ICO are taken (ICO and WebP through the TwelveMonkeys ImageIO readers, BSD-3-Clause), SVG, JPEG XL, files over 1 MB and pictures under 32 pixels are not. The logo is stored as a PNG of 128 by 128, fitted whole on a transparent ground, in `company_logos`; the company keeps only what was tried (`logo`), so a refused link is not downloaded again.
