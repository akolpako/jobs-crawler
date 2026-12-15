# Tests

The rules hold for every test of the server, slice and embedded-Mongo tests included. An agent that has the `java-junit` skill loads it before writing or changing a test; its parts on Mockito and on out-of-process resources are for unit tests only. How to run the tests: [development.md](development.md).

## Server

- **Test data comes from a fixture.** Fixtures live in `domain/fixture`. A type that has one is never built with `new` or its factory in a test, an expected value included; a missing customization is a new `withXxx()`. Only the type's own test (`RunTest` for `Run.start`) calls them. A run is `RunFixture.collect()` or `RunFixture.evaluation(stage)`; criteria stored as the first version are `CriteriaFixture.create().firstVersion(at)`.
- **Ids do not depend on other tests.** A fixture keeps no static mutable state: no static counter, no `synchronized`. A default id is a constant (`vacancy-1`); a test that stores two gives the second its own with `withXxx()`. Ids that must differ in one test come from an instance the test owns (`Journeys`), so a failing test shows the same ids alone and in the suite. `TestArchitectureTest` checks the static state and the calls of the point above.
- **A vacancy in a status:** `VacancyFixture` for stored state, `Journey` (started by `Journeys`) only when the test reads the history or the times of transitions. Both are stored through `StoredVacancies.store`. A band is `Band`; `VacancyFixture.rated` and `Journey.rated` give different scores (the fixture's need not follow from the criteria).
- **A check that repeats goes into an Assert.** Domain Asserts live in `domain/assertion`, adapter ones next to the adapter (`*Assert`): look there before writing a check. A type with an Assert is checked through it; a chain that appears in a second test class becomes a method on the Assert. Recursive-comparison settings live only in the Assert's `hasSameStateAs`. No `void assertXxx(...)` helpers.
  - An Optional or a single list element goes to the Assert through its factory: `assertThat(repository.findById(id)).get(VacancyAssert.VACANCY)`, `singleElement(RunAssert.RUN)`.
  - A REST error is checked through `ProblemAssert.isProblem(status, detail)`, not by its status alone; an MCP tool call through `ToolCallAssert`.
  - The requests a `FakeVacancySource` received are checked through `SourceRequestsAssert`: picking requests of one kind lives there, not in tests.
  - A raw Mongo document is read by `StoredDocuments` and checked through `StoredDocumentAssert`. Old documents built in Arrange stay `new Document(...)` or `Document.parse(...)`.
  - A call to a mock is checked by `verify` with the expected arguments; a record argument needs no `ArgumentCaptor`.
- **A helper needed by a second test class moves** to the fixture, the fake or the Assert. It is never copied. Reading a document back from a fake is a method of the fake: `vacancies.get(id)`, `vacancies.get(vacancy)` for the stored state of a vacancy, `runs.get(id)`; they throw when the document is missing.
- **A fake that misbehaves for one scenario extends its `Forwarding*` base** in `application/fake` (`ForwardingRunRepository`…) and overrides only the calls the scenario changes: the second insert fails, a write loses to another instance. The fakes themselves get no failure hooks: they behave like the real store. Only `application/fake` implements a port of `application/port/out`; `TestArchitectureTest` checks it.
- **Declared once.** A constant, helper or `@BeforeEach` used by several `@Nested` groups lives on the outer class. Tests of one service split over several classes share fakes and one assembly of the service through an abstract base next to them (`CollectHarness` for the `CollectService*Test` classes); a constant or helper of one class stays in that class.
- **No comments in tests.** Name the constant, the method, the test double or the `@Nested` group instead: `HALF_PAST_MIDNIGHT_16_NOV_ZURICH`, `rejectedAgo(key, ago)`, `AnotherInstanceWritesFirst`. Javadoc only on the API that tests share, and only where the name cannot say it: fixtures, Asserts, fakes, abstract contract methods and the test infrastructure (`EmbeddedMongo`, `E2eServer`, `McpCalls`). A test class, its constants, helpers and nested doubles carry none.
- **No `for`, `while`, `if`, `try` in a `@Test` body:** `allSatisfy`, `@ParameterizedTest` or a named helper. Test doubles may use them, but not as a lambda or anonymous class written in the test body: that is a named helper too. PMD (`config/pmd/tests.xml`, `NoControlFlowInTestBody`) checks the bodies of `@Test` and `@ParameterizedTest` methods in `mvn verify`; there is no exception.
- **Mongo in a test.** A test that needs Mongo imports `EmbeddedMongoConfiguration`: every such context connects to one embedded MongoDB per test run, and `CleanEmbeddedMongo` deletes all documents before and after each test method, keeping collections and indexes, so a test's data never reaches the startup of the next context. Seed data in `@BeforeEach`; data written while the context starts is gone by the time a test runs.
- **Surefire shows 0 tests for a class with `@Nested`** in its `.txt` report: read the lines of the nested classes. The contract tests of the repositories are flat, because `@Nested` in an abstract contract breaks the Spring context.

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

## UI

- **An API error is answered with `flushProblem(request, status, detail)`** (`ui/src/app/api/problem-testing.ts`), the body the server sends; a network failure or a 503 without body stays `flush(null, {status: 503})`.
- **`whenStable` waits for open HTTP requests:** call `TestBed.tick()` and answer the request first, then `whenStable`.

## End-to-end tests

`npm run e2e:docker` in `ui/` is the only way to run them; `npx playwright test` without it refuses. How it works: [development.md](development.md#end-to-end-tests).

- **A test may change any data:** each worker has its own server and database, and the reset before the next test restores it. Fewer workers (`E2E_WORKERS=1`) help when hunting a flaky test.
- **The screenshots are Linux baselines,** one set for every machine. After an intended change `npm run e2e:docker -- --update-snapshots=changed` takes them again: look at every picture that changed. The threshold is 100 pixels, not a share of the page.
- **A new ARIA snapshot** (`ui/e2e/aria`, `expectStructure`) is written with `--update-snapshots=missing`: `=changed` does not write a missing file, and the test passes anyway.
- **`ENOSPC` in the log of a container** means the disk of the Docker VM is full: see `docker system df`.
