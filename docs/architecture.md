# Architecture

Hexagonal, one Maven module:

| Package | Contents |
|---|---|
| `domain` | model and rules, plain Java |
| `application` | use cases and ports (`port.in`, `port.out`), plain Java |
| `adapter.in.rest` | REST API for the UI |
| `adapter.in.mcp` | MCP tools for the agent |
| `adapter.in.scheduler` | scheduled runs |
| `adapter.in.startup` | work done on every start: the schema steps, loading the preset, closing interrupted runs, recognising the spellings of places that wait and taking back the marks "possibly the same" between different towns |
| `adapter.out.mongo` | the stored documents (`*Document`); its parts `repository` (the repositories and stores of the outbound ports), `secret` (the file of the master key and the encryption of the AI provider's key with it), `lock` (ShedLock locks), `schema` (schema version, steps on raw documents, indexes, checks of the stored data at the start) and `archive` (export and import files) |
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
| `place` | places (country, region, city, district), the spellings of the sites that name them, their marking (by the server where its directory leaves no doubt, by the filter agent in its batches, or by the user), merge and delete; what the server knows of places (regions of Unicode CLDR, cities of GeoNames) and the files of the towns of the countries (downloaded unasked only for those the sites search) |
| `model` | the provider, its key, the AI settings, the price table and the choice of model, the count of tokens |
| `cv` | the one CV, its parsing, its checks without a model and the recommendations to it |
| `shared` | what several resources of the layer use |

A resource that outgrows one package splits into sub-packages named after its parts (`adapter.in.rest.config.source`, `domain.cv.advice`); the packages of a layer have no cycles.

`ArchitectureTest` checks these borders: `domain` and `application` know neither Spring nor MongoDB, the layers and the resources of a layer depend one way, and beans keep no state, because instances can share one database ([code-style.md](code-style.md#state)).

## The model of an AI task

What the server asks a model for is one of the eight tasks of `AiTask`: the card check, the hard rules, the check of their rejections, the company briefs, the rating, the translation, the review of the CV and its fit to a vacancy. `TaskModels` is the only place that turns the settings into the model of a task (`ArchitectureTest`): the services ask it for a task and never pick a model themselves. A model is always a `ModelRef`, the provider and the name together, and goes with the effort to ask it with (`Effort`, none for a model without levels); a run records what each of its tasks worked with (`RunTask`). The settings hold one `TaskChoice` for each task (`AiSettings`): a preset, a model by hand, off, or not chosen yet. The switches `evaluate` and `prepare` (`StageWorker`) govern only what the server starts: the use cases of the built-in evaluation and of the CV advice check them, the MCP tools do not. `ProviderAccess` is what a provider is reached with, today always a key. What every provider's client shares lies in `adapter.out.model.http`: attempts and pauses, cancelling, timeouts, and a log without headers and bodies; a provider adds its `ProviderDialect` and passes `ProviderClientContract`. The older settings with one tier or two models (`ModelSettings`) are only a view of them for `/api/model/settings`.

## Changing the stored documents

When a change needs a schema step and which rules it follows: [code-style.md](code-style.md#stored-data). How the steps work:

- **A step** is a `SchemaStep` at the end of `SchemaSteps` with the next number, and `SchemaSteps.LATEST` moved to it. The change itself stands behind a port: raw documents in `adapter.out.mongo.schema`, domain rules through a use case.
- **On every start,** before the indexes and before the web server takes requests, the server runs the steps the database has not gone through. The number is in the collection `schema` (`{_id: "schema", schemaVersion: <n>}`); a database without it goes through all. One instance runs them under the lock `schema` while the others wait.
- **A step must be safe to run again:** one interrupted halfway runs again on the next start.
- **A database newer than the server stops the start.** An export carries the number in `schemaVersion`, and an archive newer than the server is refused.

## Stopping a collection

The user stops a whole start: its sources share one lock, so stopping one of them would not let the next collection begin. The request is a flag in the document of each running run (`stopRequested`), so the instance that takes it need not be the one that collects.

- **The collector looks for it** between its steps, before each request and every 2 seconds of a wait. A new step or wait of the collection goes through `CollectProgress.requireNotStopped` or `PoliteCaller`.
- **The flag changes the version of the run.** A write of the collector that loses to it takes the flag over and is repeated; a run that another instance closed is still lost.
- **`CollectionStoppedException` ends a source.** It is no `SourceException`: those are errors of the source, and the run goes on after some of them.
- **A stopped run is `ok` with the mark `stopped`.** It is not a complete search, and it counts as a collection for the schedule, so a restart does not start again what the user stopped.

## Adding a site

A job site is one adapter and its test. The collector, the REST API and the UI find adapters through the beans, so no other code changes.

**1. The adapter.** A package `adapter/out/source/<site>/` with a `package-info.java` marked `@NullMarked` and a Spring `@Component` that implements `VacancySource`. Each call is one request; pauses, retries, budgets and the order of work are the collector's.

| Method | What it gives |
|---|---|
| `id()`, `badge()`, `countries()` | the name, letter and colour in the UI; an empty set of countries means the whole world |
| `termsUrl()`, optional | the page of the site's terms, linked in Onboarding and in Settings → Sources; declared only once the owner has read the terms at that address |
| `defaultConfig()` | switched off, the limits the site tolerates, no keywords: what to search is the user's choice |
| `search` | one page of cards. It gets the period to look back over (from the start of the last complete search, a day to 30 days; a week before the first); a site that lists every open posting ignores it |
| `fetchText` | the text of a posting |
| `isOpen` | whether the posting is still open |
| `session(answers)` | the source for the requests of one run, with the guest cookies of that run if the site sets any. It reports the status and `Retry-After` of every answer of the site to `answers`, once, also when the answer cannot be used; the collector makes the record of the run from it. An answer of the employer's page is not reported |
| `locationRefusal(location)`, optional | why the site cannot search in this kind of location, as a `Message` with its key in the three `messages*.properties`. Settings refuses such a new location; a collection skips its searches, writes the reason to the run's errors and spends no request |

What the adapter must keep to:

- **Facts.** Those of the search card (salary, language, workplace, employment type) go into the card's `Attrs`. Those that come only with the text go into `PostingText`: they fill the vacancy's empty facts and never replace the card's.
- **Redirects are not followed** (`spring.http.clients.redirects: dont-follow`). A 3xx reaches the adapter, which maps it by its code and `Location` and never asks that address.
- **A posting that only links to the employer's page:** `fetchText` may read it through the shared `EmployerPage`. It is one more request, to another host; whatever fails there is a `SourceException`, never a block of the source. It does not ask `localhost`, a name ending in `.localhost`, `.local` or `.internal`, or a numeric loopback, private IPv4, link-local, unspecified or multicast address, neither first nor as the target of a redirect (`LocalHosts`, the rule of logos and home pages too). The rule is not complete: other names (one without a dot or with a trailing dot, a public name that resolves to a local address) and some other addresses (IPv6 `fd00::/8`) pass.
- **An unknown answer is not an empty page.** When the first page is not a search result the adapter knows (another layout, no field that tells an empty result, not a list), it throws `SourceException`.
- **No guess about a closed posting.** When the answer does not tell, `isOpen` throws `SourceException`, and the vacancy is not closed.

| The site answers | The adapter throws |
|---|---|
| 429, 403, a captcha page | `SourceBlockedException`, with the moment its `Retry-After` names (`RetryAfter.of`) |
| 5xx, a timeout | `SourceUnavailableException` |
| the vacancy is taken down | `VacancyNotFoundException` in `fetchText`; `isOpen` returns `false` |

**2. The test,** in the same package of `src/test`, extends `VacancySourceContract` and answers its `given…` methods with made-up responses that keep the structure of the site's answers (`MockRestServiceServer`, no network). They lie in `src/test/resources/<site>/`, and its `SOURCES.md` says what each file stands for. The contract checks the default config, the cards, the text, a taken down vacancy, a block, an unknown first page and the `Accept` and `User-Agent` sent; the test adds what is particular to the site.

On the next start the source shows up in Settings → Sources, switched off.

## UI

`ui/` is Angular with Tailwind; the same server serves the built files and answers `index.html` for UI addresses such as `/collect/runs`, so a reload stays on the page. Under `npm start` the dev server proxies `/api` and keeps the `Host` header, so the checks of `Host` and `Origin` (`OriginFilter`) pass on `localhost` without `JOBS_WEB_ALLOWED_ORIGINS`.

Shared widgets live in `ui/src/app/shared/`, one folder and test each ([ui-rules.md](ui-rules.md)). They take their data through inputs and import neither `@angular/common/http` nor `@angular/router` (ESLint). What links to routes, the rail and the strip of the five stages, lives in `ui/src/app/shell/`.

| Screen | Shows |
|---|---|
| Digest | the five stages, what needs attention, the funnel, why you reject, the sources of today |
| Collect | the runs, every raw vacancy with its status, the decisions on duplicates |
| Evaluate | what was filtered by which rule, what was rated, what waits, the runs |
| Review | the new vacancies by band, the watch list, possible duplicates, what you rejected lately |
| Prepare | your CV with its checks, and the vacancies to apply to |
| Applied | the applications with their events and follow-ups |
| Companies, Vacancy | briefs, blocks, watches and merges; one vacancy with its history |
| Settings | proposals, criteria, sources, title filter, schedule, places, export and import, AI, language |
| Onboarding | ten pages, shown instead of the app while the database has no settings |
