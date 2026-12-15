# Contributing

## How to contribute

- **A bug or a site that stopped working** is an issue first: what the run or the screen says, word for word, and no text of a vacancy.
- **A new site or a new country** is an issue before it is code. Whether a site is taken depends on its terms of use, and that is the owner's decision. A country is a small file: [docs/countries.md](docs/countries.md); a site is one adapter: [docs/architecture.md](docs/architecture.md#adding-a-site).
- **A small fix** needs no issue: open the pull request.
- **To build and run the code** see [docs/development.md](docs/development.md): Java 25, Maven, Node 26 and Docker.
- **A pull request is one piece of work.** Its description says what changes for the user and which decisions were taken. The checks of [Checks before a push](#checks-before-a-push) pass on your machine before you open it; CI runs them again.
- **Your contribution is under Apache-2.0**, the licence of the repository. Send only what you wrote yourself.

The rest of this file is the rules the code, the tests and the commits follow. The build enforces most of them.

## Code style

Java is formatted by palantir-java-format: run `mvn spotless:apply` before a commit; `mvn verify` fails on unformatted code (`spotless:check`).

### Nullness

Nullness is part of every signature and is checked at compile time.

- **Non-null by default.** Every package has a `package-info.java` annotated with JSpecify `@NullMarked`. Inside it, parameters, return values, fields and record components are non-null unless marked otherwise. `ArchitectureTest` fails on a class in a package without `@NullMarked`.
- **Mark every nullable input and output with `@Nullable`** (`org.jspecify.annotations.Nullable`): parameters, return types, fields, record components. It is a type-use annotation, so it goes right before the type: `public @Nullable String city()`, `@Nullable LocalDate postedAt`, `static <E extends Enum<E>> @Nullable E parse(...)`.
- **Do not write `@NonNull`.** It is the default; repeating it is noise.
- **Say when a value is null** in the Javadoc of anything `@Nullable`: `{@code null} when the source does not give one`.
- **No null collections.** Return an empty list, set or map. A lookup that may find nothing returns `Optional`; fields and parameters do not use `Optional`.
- **Data of a status lives in the status.** A field that makes sense only in one status or after one stage is not a nullable field next to the status: it is a component of a sealed type, so a wrong combination does not build. `VacancyState` carries the fail word of `title_rejected`, the reason of `rejected` and the preparation from `preparing` on; `Evaluation` is `NotEvaluated`, `CompanyBlocked`, `Screened` (hard rules judged) or `Rated`; `RunState` gives only a finished run its end. Readers switch over the type or take an `Optional` (`vacancy.preparation()`, `evaluation.findRating()`); documents, REST and MCP keep their flat nullable fields, and the adapter maps them. `@Nullable` stays for what does not follow from the status: facts a site did not give (`company`, `city`, `postedAt`), the id and version before the first save, a lease that may be released or run out in any status.

Wrong:

```java
private VacancyStatus status;
private @Nullable String rejectReason;   // set only when status == REJECTED
```

Right:

```java
private VacancyState state;              // VacancyState.Rejected(reason, label, preparation)
```

- **Check data from outside at runtime.** Static types do not protect against a Mongo document, an HTTP body or a site's response: constructors and `restore` factories validate with `Objects.requireNonNull` or explicit checks.
- **Read a nullable getter once.** NullAway does not assume two calls return the same value: copy it into a local, check the local, use the local.

[NullAway](https://github.com/uber/NullAway) runs inside Error Prone on every `mvn compile` and fails the build on a possible null dereference or a possibly null value passed where non-null is expected. Test sources are not checked.

### State

Several server instances may share one database, so the server keeps no state between calls.

- **Beans are stateless.** Every field in `application` and `adapter` is `final`, and nothing is `synchronized`; `ArchitectureTest` checks both. Mutable collections in final fields are a review matter. Only objects of one call may change (`CollectProgress`, `CardIntake`, `SourceThrottle`, `PoliteCaller`, `TextFetch` of one collection run, the writer of one HTML conversion).
- **Documents carry a version.** `vacancies`, `companies`, `runs`, `settings`, `sources`, `places` and `place_aliases` are written with optimistic locking (`@Version`, `MongoOperations.save`); a stale write throws `ConcurrentUpdateException`. A use case that reads, changes and writes wraps it in `OptimisticRetry` and reads inside the retried block; a bulk change retries one document at a time.
- **Partial updates bump the version** (`$inc` on `version`), or a whole write of an older copy would undo them.
- **Uniqueness lives in indexes**, not in locks: one running run per stage, source and built-in run (the agent and a built-in run each keep their own record of an evaluation stage), one company per `nameKey`, one place per code and per `nameKey` under its parent, one spelling of a place per key. A duplicate key means another instance got there first.
- **One collection at a time** on all instances through the `collect` lock (`CollectLock`, ShedLock in Mongo).

### Stored data

A stored document outlives the code that wrote it: a user updates to a newer version and expects the database to open.

- **A change starts on a database written by any earlier version,** with no step by hand.
- **A new field reads with a default** when a document lacks it; nothing more is needed.
- **A document the new code cannot read otherwise gets a `SchemaStep`:** appended to `SchemaSteps` with the next number, `SchemaSteps.LATEST` moved to it, safe to run again, with a test that runs it on a document of the old shape. How the steps run is in [docs/architecture.md](docs/architecture.md#changing-the-stored-documents).
- **A step that reached `main` is never edited, removed or renumbered.** Databases have gone through it: a fix is a new step.
- **A field is not renamed and does not change its meaning in place.** Add the new one, move the data in a step, drop the old one in the same step.
- **What users keep outside the database holds to the same rule:** an export archive of an older `schemaVersion` still imports.
- **A preset directory is the exception.** Loading one at start (`JOBS_PRESET`) is a tool for tests, the test stand and a demo copy, not a way to keep a configuration: its format may change, and `presets/example` changes with it in the same commit.
- **There is no way back, and none is promised.** A server older than its database does not start; two versions of the server never share a database. The way back for a user is the backup taken before the update.

Wrong:

```java
record SourceDocument(String id, List<String> searchWords) {}   // renamed from `keywords`: stored sources lose theirs
```

Right:

```java
record SourceDocument(String id, List<String> searchWords) {}   // and a SchemaStep that moves `keywords` to it
```

### Design

- **One reason to change a class.** A use case service orders the steps of one use case; a separate concern (the run journal of a stage, a cache of companies for one call) is its own class. A rule that changes an entity's state lives in the domain type, not in the service.
- **Size is a signal.** About 300 statements in a class and 30 in a method (comments and blank lines do not count), cognitive complexity below 15, at most 5 parameters; record components are not parameters. Past that, split the class or method, or bring the parameters together in a record; staying past it needs a reason in the review. PMD (`config/pmd/ruleset.xml`: `NcssCount`, `CognitiveComplexity`, `ExcessiveParameterList`) checks these limits on `src/main` in `mvn verify` and fails the build past them. A justified exception is a `@SuppressWarnings("PMD.<Rule>")` on that one class or method with the reason in a comment next to it, never a looser threshold.
- **Javadoc says why, not what.** Only on public API and only where the name and the types do not say everything. No references to the plan or to other documents outside the repository: state the fact itself. No retelling of the signature and no history of the decision; that is in the commit.
- **One file per carried type.** Views and DTOs of a resource live in their own files next to the tool or controller that uses them, not nested in it. A nested type is a private detail of one class; in `adapter.in` it is never `public` (`ArchitectureTest`).
- **A refusal has its own type.** What the client must fix is an `InvalidValueException` (wrong data: REST 400) or an `IllegalTransitionException` (the state does not allow the change: REST 409), both `RefusedException` of `domain`, or an exception of a port (`UnknownVacancyException`, `ConcurrentUpdateException`…). Their message goes to the client as it is. `IllegalArgumentException` and `IllegalStateException` stay for invariants, Mongo documents and source answers: like any other exception they are a fault of the server, REST answers 500 and MCP a general error text, both with `log.error` and the stack. REST and MCP catch only the refusals, never `RuntimeException` or the two standard ones. A refusal is shown in the user's main language: it carries a `Message` (a key and its values), not a ready text. To add one, put a constant in the enum of keys of its resource next to the code that refuses (`VacancyRefusal`, `ConfigRefusal`…; key `<resource>.<what>`), write its template in `src/main/resources/i18n/messages.properties`, `messages_ru.properties` and `messages_de.properties` (`MessageFormat`: an apostrophe is `''`, input of the user or the agent is a value `{0}`, never part of the template), and throw `new InvalidValueException(VacancyRefusal.NOT_LINKED.with(id))`. No word agrees with a number: the number stands after a colon or as a quantity (`characters: 120`). `MessageCatalogTest` checks that the keys and placeholders match in all three files. `getMessage()` is the English text, which goes to the log; the adapters write `message()` in the main language.
- **A package per resource.** `domain`, `application`, `port.in`, `port.out`, `adapter.in.rest` and `adapter.in.mcp` split into the same resources (`collect`, `evaluation`, `vacancy`, `company`, `config`, `run`, `review`, `pipeline`, `tracker`, `duplicate`, `proposal`, `place`, `onboarding`, `model`, `cv`; `shared` for what several of them use; [docs/architecture.md](docs/architecture.md)). A new class goes into the package of its resource; a new resource is a new package in each layer it reaches. Within a layer the resources depend on each other one way only, which `ArchitectureTest` checks; a type another resource needs is `public`, the rest stay package-private. A package past 30 files splits or records why it does not. It splits into sub-packages named after its parts, inside its resource. In `ui/src/app/shared/` a widget imports neither `@angular/common/http` nor `@angular/router` (ESLint): it takes its data through inputs; what links to routes lives in `shell/`.
- **Flat control flow.** Return early instead of nesting `if`s, no `else` after `return` or `throw`. A `switch` over an enum or a sealed type is an exhaustive switch expression without `default`. A private method does one step and is named after its intent.

Wrong:

```java
/** Leases batches (plan §6). A lease is a field of the vacancy (plan §4.1) ... */
public class EvaluationService implements EvaluateUseCase {
    // batches, verdicts, the run journal and a cache of companies in 480 lines
```

Right:

```java
/** Hands out batches of vacancies to the agent and takes its verdicts. */
public class EvaluationService implements EvaluateUseCase {
    private final StageJournal journal;
```

### Tests

The rules below hold for every test here, slice and embedded-Mongo tests included. An agent that has the `java-junit` skill loads it before writing or changing a test: its rules on fixtures, asserts, comments and control flow are the same; only its parts on Mockito and on out-of-process resources stay with unit tests.

- **Test data comes from a fixture.** Fixtures live in `domain/fixture`. A type that has one is never built with `new` or its factory in a test, an expected value included; a missing customization is a new `withXxx()`. Only the type's own test (`RunTest` for `Run.start`) calls them. A run is `RunFixture.collect()` or `RunFixture.evaluation(stage)`; criteria stored as the first version are `CriteriaFixture.create().firstVersion(at)`.
- **Ids do not depend on other tests.** A fixture keeps no static mutable state: no static counter, no `synchronized`. A default id is a constant (`vacancy-1`); a test that stores two gives the second its own with `withXxx()`. Ids that must differ in one test come from an instance the test owns (`Journeys`), so a failing test shows the same ids alone and in the suite. `TestArchitectureTest` checks the static state and the calls of the point above.
- **A vacancy in a status:** `VacancyFixture` for stored state, `Journey` (started by `Journeys`) only when the test reads the history or the times of transitions. Both are stored through `StoredVacancies.store`. A band is `Band`; `VacancyFixture.rated` and `Journey.rated` give different scores (the fixture's need not follow from the criteria).
- **A check that repeats goes into an Assert.** Domain Asserts live in `domain/assertion`, adapter ones next to the adapter. A type with an Assert is checked through it; a chain that appears in a second test class becomes a method on the Assert. Recursive-comparison settings live only in the Assert's `hasSameStateAs`. No `void assertXxx(...)` helpers. The Asserts so far:
  - `RunAssert` (`isOk`, `hasFailedWith`, `hasMarks`, `hasCounters`, `hasSameStateAs`) and `RunsAssert` for a list of runs: `RunsAssert.assertThat(runs).singleElement().isOk()`;
  - `VacancyAssert` (`hasStatus`, `isTitleRejectedFor`, `isRejectedFor`, `hasLastChange`, `hasSameStateAs`…), navigating to `EvaluationAssert` through `evaluation()` and to `SourceRefAssert` through `firstSource()`;
  - `ToolCallAssert` for an MCP tool call (`isJson`, `containsJson`, `isError`), in `adapter/in/mcp/shared`;
  - `ProblemAssert` for a REST error (`isProblem(status, detail)`: status, `application/problem+json` and the whole `detail`), in `adapter/in/rest/shared`. An error answer is checked through it, not by its status alone; other fields of the problem (`runIds`) stay plain AssertJ on the same `MvcTestResult`;
  - `SourceRequestsAssert` for the requests a `FakeVacancySource` received (`hasRequests`, `hasSearched`, `hasFetchedTexts`, `hasCheckedOpen`, `hasNoRequests`), in `application/fake`. Picking requests of one kind lives there, not in tests;
  - `StoredDocumentAssert` for a raw Mongo document (`hasField("preparation.files[0].kind", "letter")`, `hasFields`, `hasNoFields`), in `adapter/out/mongo`. The document is read by `StoredDocuments` (import it into the context): `documents.assertThat(VacancyDocument.COLLECTION, id)`. Old documents built in Arrange stay `new Document(...)` or `Document.parse(...)`.

  A call to a mock is checked by `verify` with the expected arguments; a record argument needs no `ArgumentCaptor`.

  In the UI tests an API error is answered with `flushProblem(request, status, detail)` (`ui/src/app/api/problem-testing.ts`), the body the server sends; a network failure or a 503 without body stays `flush(null, {status: 503})`.

  An Optional or a single list element goes to the Assert through its factory: `assertThat(repository.findById(id)).get(VacancyAssert.VACANCY)`, `singleElement(VacancyAssert.VACANCY)`, `get(RunAssert.RUN)`.

- **A helper needed by a second test class moves** to the fixture, the fake or the Assert. It is never copied. Reading a document back from a fake is a method of the fake: `vacancies.get(id)`, `vacancies.get(vacancy)` for the stored state of a vacancy, `runs.get(id)`; they throw when the document is missing.
- **A fake that misbehaves for one scenario extends its `Forwarding*` base** (`ForwardingRunRepository`, `ForwardingVacancyRepository`, `ForwardingCompanyRepository`, `ForwardingApplicationRepository` in `application/fake`) and overrides only the calls the scenario changes: the second insert fails, a write loses to another instance. The fakes themselves get no failure hooks: they behave like the real store. Only `application/fake` implements a port of `application/port/out`; `TestArchitectureTest` checks it.
- **Declared once.** A constant, helper or `@BeforeEach` used by several `@Nested` groups lives on the outer class. Tests of one service split over several classes share fakes and one assembly of the service through an abstract base next to them (`CollectHarness` for the `CollectService*Test` classes); a constant or helper of one class stays in that class.
- **No comments in tests.** Name the constant, the method, the test double or the `@Nested` group instead: `HALF_PAST_MIDNIGHT_16_NOV_ZURICH`, `rejectedAgo(key, ago)`, `AnotherInstanceWritesFirst`. Javadoc only on the API that tests share, and only where the name cannot say it: fixtures, Asserts, fakes, abstract contract methods and the test infrastructure (`EmbeddedMongo`, `E2eServer`, `McpCalls`). A test class, its constants, helpers and nested doubles carry none.
- **No `for`, `while`, `if`, `try` in a `@Test` body:** `allSatisfy`, `@ParameterizedTest` or a named helper. Test doubles may use them, but not as a lambda or anonymous class written in the test body: that is a named helper too. PMD (`config/pmd/tests.xml`, `NoControlFlowInTestBody`) checks the bodies of `@Test` and `@ParameterizedTest` methods in `mvn verify`; there is no exception.

Wrong:

```java
private Vacancy reloaded(Vacancy vacancy) {             // copied in three test classes
    return vacancies.findById(vacancy.id()).orElseThrow();
}

/** 00:30 on 16 November in Zurich. */
private static final Instant NOW = Instant.parse("2026-11-15T23:30:00Z");

assertThat(run).extracting(Run::status, Run::errors)    // the same chain in three classes
        .containsExactly(RunStatus.FAILED, List.of("jobs.ch answered 503"));
```

Right:

```java
private static final Instant HALF_PAST_MIDNIGHT_16_NOV_ZURICH = Instant.parse("2026-11-15T23:30:00Z");

RunAssert.assertThat(run).hasFailedWith("jobs.ch answered 503");
```

A test that needs Mongo imports `EmbeddedMongoConfiguration`: every such context connects to one embedded MongoDB per test run, and `CleanEmbeddedMongo` deletes all documents before and after each test method, keeping collections and indexes, so a test's data never reaches the startup of the next context. Seed data in `@BeforeEach`; data written while the context starts is gone by the time a test runs.

## What never goes into the repository

The repository is public. What lands in it, in a file, a commit message, a pull request or an issue, stays readable for good.

- **No personal data.** Names, e-mail addresses and phone numbers of real people stay out; a contact in an example is on `example.com`. `scripts/agent-checks.sh` refuses a changed file with an address outside `example.com`, `example.org` and `example.net` or with a phone number.
- **No content of others.** Texts of vacancies, saved answers and pages of sites, companies' logos and screenshots with real data stay out. A test answer keeps the structure of the site's answer, and every text, name, number and address in it is made up.
- **No real companies** in tests, mockups, e2e data and screenshots: their names are made up.
- **No story of your own requests.** Dates of checks, numbers of requests, blocks and addresses stay out of the documentation, code comments, commit messages and the texts of pull requests and issues. Documents describe what the program does, not what one run of it met.
- **Dependencies under a permissive licence.** A new library in the product is under Apache-2.0, MIT, BSD, EPL or a licence as permissive; GPL, AGPL, SSPL and "noncommercial" licences are not taken. The description of the change names the licence.
- **Data files, fonts and pictures only with a licence that allows redistribution.** The licence text lies next to the file, and a line in the root `NOTICE` names it.
- **No code copied from other projects.** Ideas and facts are taken from them, never their code.
- **No logos of the job sites, no published builds.** The jar and the images are built by each user and are not published.
- **A new site adapter** is switched off by default, sends an honest `User-Agent` and is written after reading the site's terms. How an adapter identifies itself to a site is the owner's decision.
- **Pictures of the app come from the test data.** The screenshots of the tests and the pictures of the README are taken from `E2eData`, never from an installation in use: [docs/images/README.md](docs/images/README.md).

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

## Commits

- **Subject up to 72 characters:** what was done, in English, imperative or a noun phrase, no period at the end: `Undo for a removed hard rule`.
- **Details go in the body**, after a blank line, wrapped at 72: what changed for the user, the decisions taken, what old documents do without a migration.
- **One piece of work, one commit** where possible; a review fix of it is its own commit.
- **A branch and a pull request.** Work goes into a branch and a pull request to `main`. The owner merges it.
- **Done means merged and green.** A piece of work is finished when its pull request is merged and CI on `main` is green; a red run is fixed before the next one.

Wrong:

```
Undo for a removed hard rule: the criteria page keeps a removed rule for 10 seconds and puts it back in its place when the user presses Undo, ...
```

Right:

```
Undo for a removed hard rule

The criteria page keeps a removed rule for 10 seconds and puts it
back in its place when the user presses Undo. The rule is gone for
good once the page is saved. ...
```

## UI work

- **Read the rules first.** Before any change to the interface read `design/RULES.md` whole: the house rules of every screen, the layout, the tokens, which shared widget does what, the behaviour and the glossary. How a screen looks and behaves now is in its code, its tests and on the test stand. A text of the interface names a thing as the glossary does, in all three languages.
- **A UI change is done when,** on top of its own criteria, the empty state, a loading error, a 409 conflict (where the screen saves), the 390px width and the dark theme are each covered by a test or a screenshot, and axe passes. Accessibility is checked in e2e with `@axe-core/playwright` (an example is in `ui/e2e/criteria.e2e.ts`).
- **Every text of the interface comes from the catalogs** of `ui/src/app/i18n/` in all three languages: a key in `en.ts`, and the same key in `ru.ts` and `de.ts`, which `ng build` refuses to build without (`Catalog`). A component takes `protected readonly t = inject(I18n).t` and writes `{{ t().settings.parts.language }}`; a text with a number, a name or a case is a function of the catalog (`plural` for the forms of a count), dates and numbers come from `I18n.formats()`. `npm run lint` (`i18n:check`) refuses a text node or a static `aria-label`, `title`, `placeholder` or `alt` with letters in a template; a word that is the same in every language (`LinkedIn`) goes into the words of `ui/scripts/i18n-allow.json`, whose folders are those not translated yet. A string in TypeScript is not checked by the script: the review checks it.
- **A class in a template never has the name of a Tailwind utility** (`fixed`, `sticky`, `hidden`, `block`…): the utilities are global and change the layout.

## Versions

- **A change a user would notice has a line in `CHANGELOG.md`** under Unreleased, in the same pull request, and under **Updating** what it asks of them: a copy of the skill to make again, a setting to check, a change of the stored documents (a schema step) so that they take the backup seriously. Nothing to do is also an answer.
- **A version is a tag `vX.Y.Z` on `main`,** set by the owner, never by a pull request. The number lives only in the tag: `pom.xml` and `ui/package.json` keep theirs and the application shows none. The tag stands on the head of `main` after the release pull request is merged: it renames Unreleased of `CHANGELOG.md` to the version with its date, puts an empty Unreleased above it, and nothing else. CI is green on that commit. A commit of only `*.md` files starts no CI run of its own, so for it the last run before it counts, provided every commit since that run changed only `*.md` files.
- **Two commands, run by the owner, set a version:** `scripts/release.sh prepare X.Y.Z` opens the pull request that renames Unreleased; after its merge `scripts/release.sh tag` checks the tag, Unreleased and CI, asks, and pushes only the tag.
- **Users install and update to the newest tag,** so what lies on `main` after it reaches them only with the next version.

## Checks before a push

- **Everything passes locally first:** `mvn verify`, and in `ui/` `npm run lint` (`api:check`, `i18n:check`, then `ng lint`), `ng test`, `ng build` and the whole `npm run e2e:docker`. While working run only the e2e files you touched (`npm run e2e:docker -- review.e2e.ts`); the whole set runs once, before the first push.
- **A changed look takes the README pictures again:** `scripts/readme-images.sh` (a few minutes, needs ffmpeg); look at each picture before committing it. CI does not run it.
- **A changed REST DTO is regenerated:** `scripts/openapi.sh` rewrites `api/openapi.yaml` and `ui/src/app/api/generated/openapi.ts`; both go into the same commit. `mvn verify` and `npm run lint` fail on a stale one.
- **One piece of work, one pull request.** Its first push comes after the local checks; review and CI fixes are later pushes to the same branch. Keep pushes few: each one starts a full CI run of about 11 minutes, so the fixes of one round go out together.
- **CI runs the whole set on the pull request,** e2e included. On `main` after the merge it runs without e2e. A change of only `*.md` files starts no CI (`paths-ignore` in `ci-queue.yml`).
- **Surefire shows 0 tests for a class with `@Nested`** in its `.txt` report: read the lines of the nested classes. The contract tests of the repositories are flat, because `@Nested` in an abstract contract breaks the Spring context.
- **In Angular tests `whenStable` waits for open HTTP requests:** call `TestBed.tick()` and answer the request first, then `whenStable`.
- **The e2e checks never start the application on the host.** `npm run e2e:docker` (`ui/e2e/run-in-docker.sh`) builds the UI and the server's classes on the host and runs the server, the database and the browser in Docker; only `playwright test` runs on the host. The containers share one network namespace, which publishes on 127.0.0.1 only the ports of the servers (8101 and up) and a free port of the browser server. They are removed when the script ends, also on a failure or Ctrl+C; each run labels its own (`jobs-crawler-e2e=<run>`). The log of the servers lands in `ui/e2e-results/server.log`. `npx playwright test` without the script refuses to run.
- **The e2e screenshots are Linux baselines.** They are compared by `npm run e2e:docker` (Chromium in the Playwright image, as `linux/arm64` on every machine and in CI, so there is one set of baselines; an x86 machine emulates it; the whole set with 4 workers takes about 3 minutes on an Apple chip) and retaken by the same command (`-- --update-snapshots=changed`; then look at every picture that changed). The threshold is 100 pixels, not a share of the page. The ARIA snapshots of the structure are in `ui/e2e/aria` (`expectStructure`); a new one is written with `--update-snapshots=missing`, because `=changed` does not write a missing file and the test passes anyway. When the disk of the Docker VM is full the script fails with the log of the container that stopped (`ENOSPC`): see `docker system df`.
- **e2e runs in parallel workers, each with its own server and database** (`E2E_WORKERS`, 4 by default, 2 on CI; `E2eWorkers` serves them all from one JVM in the server's container on ports 8101 and up, worker `i` with database `e2e_i`). A test may change any data of its worker's database: the reset before the next test restores it, and other workers never see it. Fewer workers (`E2E_WORKERS=1`) help when hunting a flaky test.
