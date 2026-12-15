# Architecture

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

## Changing the stored documents

A field that a stored document may lack and that reads with a default needs nothing more. When old documents cannot be read otherwise, the change is a schema step: a new `SchemaStep` at the end of `SchemaSteps` with the next number, `SchemaSteps.LATEST` moved to it, and the change itself behind a port (raw documents in `adapter.out.mongo.schema`, domain rules through a use case). A step must be safe to run again: one interrupted halfway runs again on the next start. On every start, before the indexes and before the web server takes requests, the server runs the steps the database has not gone through (`schema` collection, `{_id: "schema", schemaVersion: 9}`; a database without it goes through all), one instance under the lock `schema` while the others wait. A database newer than the server stops the start. Exports carry the database's number in `schemaVersion`; an archive newer than the server is refused.

## Adding a site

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
