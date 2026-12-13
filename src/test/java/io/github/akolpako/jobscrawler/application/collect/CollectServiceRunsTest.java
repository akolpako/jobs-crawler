package io.github.akolpako.jobscrawler.application.collect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.SourceRequestsAssert;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.in.config.SourceWithoutAdapterException;
import io.github.akolpako.jobscrawler.application.port.in.config.UnknownSourceException;
import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.application.shared.Sleeper;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceRequestFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.run.RequestOutcome;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunRefusal;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class CollectServiceRunsTest extends CollectHarness {

    private static final Sleeper INTERRUPTED_SLEEP = duration -> {
        throw new InterruptedException();
    };

    private List<String> sourcesOf(List<String> runIds) {
        return runIds.stream().map(id -> runs.get(id).source()).toList();
    }

    @Nested
    class Launches {

        @Test
        void start_twoSources_runsShareOneLaunch() {
            sourceConfigs.replace(
                    SourceConfigFixture.create().withId("swissdevjobs").build());

            List<String> runIds = service().start(CollectCommand.ALL);

            assertThat(runIds).hasSize(2);
            assertThat(runIds)
                    .extracting(id -> runs.get(id).launchId())
                    .doesNotContainNull()
                    .containsOnly(runs.get(runIds.getFirst()).launchId());
        }

        @Test
        void start_twice_getsTwoLaunches() {
            String first =
                    runs.get(service().start(CollectCommand.ALL).getFirst()).launchId();

            String second = runs.get(serviceAt(LATER).start(CollectCommand.ALL).getFirst())
                    .launchId();

            assertThat(second).isNotEqualTo(first);
        }

        @Test
        void start_byAgent_recordsTrigger() {
            List<String> runIds = service().start(new CollectCommand(null, false, RunTrigger.AGENT));

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .extracting(Run::trigger)
                    .isEqualTo(RunTrigger.AGENT);
        }

        @Test
        void start_byUser_recordsManual() {
            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .extracting(Run::trigger)
                    .isEqualTo(RunTrigger.MANUAL);
        }
    }

    @Nested
    class Interruption {

        @AfterEach
        void clearInterruptFlag() {
            Thread.interrupted();
        }

        @Test
        void start_crashMidway_failsRunWithError() {
            twoEngineersAndAJunior();
            jobsch.failOn("text a2", new IllegalStateException("database went away"));

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasFailedWith("java.lang.IllegalStateException: database went away");
        }

        @Test
        void start_crashMidway_keepsCountersSoFar() {
            twoEngineersAndAJunior();
            jobsch.failOn("text a2", new IllegalStateException("database went away"));

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasCounters(new RunCounters(3, 3, 1, 3, 1, 4, 0, 0, 0, 0));
        }

        @Test
        void start_conflictOutsideRunRecord_failsRun() {
            twoEngineersAndAJunior();
            jobsch.failOn("text a2", new ConcurrentUpdateException(StoreRefusal.VACANCY_CHANGED.with("v1")));

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasFailedWith(ConcurrentUpdateException.class.getName()
                            + ": Vacancy v1 changed since it was read, or is gone");
        }

        @Test
        void start_runClosedByInstanceThatTookLock_stopsWithoutWriting() {
            twoEngineersAndAJunior();
            executor = otherInstanceClosesRunFirst();

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasFailedWith(CollectService.INTERRUPTED);
            SourceRequestsAssert.assertThat(jobsch).hasRequests("search java 0");
        }

        @Test
        void start_afterCrashedRun_fetchesRestWithoutNewVacancies() {
            twoEngineersAndAJunior();
            jobsch.failOn("text a2", new IllegalStateException("database went away"));
            service().start(CollectCommand.ALL);

            List<String> runIds = serviceAt(LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasCounters(new RunCounters(3, 0, 0, 0, 1, 3, 0, 0, 0, 0));
            assertThat(vacancies.findByStatus(VacancyStatus.FETCHED)).hasSize(2);
        }

        @Test
        void start_interruptedWhilePausing_failsRun() {
            twoEngineersAndAJunior();
            sleeper = INTERRUPTED_SLEEP;

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasFailedWith(PoliteCaller.CollectionInterruptedException.class.getName()
                            + ": Interrupted while waiting for the next request");
        }

        @Test
        void start_interruptedWhilePausing_keepsInterruptFlag() {
            twoEngineersAndAJunior();
            sleeper = INTERRUPTED_SLEEP;

            service().start(CollectCommand.ALL);

            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        }

        private Executor otherInstanceClosesRunFirst() {
            return task -> {
                for (Run running : runs.findByStatus(RunStatus.RUNNING)) {
                    running.fail(CollectService.INTERRUPTED, NOW);
                    runs.update(running);
                }
                task.run();
            };
        }
    }

    @Nested
    class SourceFailures {

        @Test
        void start_searchBlocked_endsOkMarkedBlocked() {
            jobsch.failOn("search java 0", new SourceBlockedException("jobs.ch search 'java' page 0: 429"));

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasMarks(RunMark.BLOCKED)
                    .hasStatus(RunStatus.OK)
                    .hasErrors("jobs.ch search 'java' page 0: 429");
        }

        @Test
        void start_searchBlocked_recordsRefusal() {
            twoEngineersAndAJunior();
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withPauseMs(8000)
                    .build());
            sleeper = clock::advance;
            jobsch.failOn(
                    "search java 1",
                    new SourceBlockedException(
                            "jobs.ch search 'java' page 1: 429", null, List.of("Retry-After", "X-Li-Fabric")));

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasMarks(RunMark.BLOCKED)
                    .hasRefusal(new RunRefusal(2, 16, List.of("Retry-After", "X-Li-Fabric"), 2));
        }

        @Test
        void start_twoRuns_eachTakesSessionOfItsOwn() {
            service().start(CollectCommand.ALL);
            serviceAt(NOW.plus(Duration.ofDays(1))).start(CollectCommand.ALL);

            assertThat(jobsch.sessions()).isEqualTo(2);
        }

        @Test
        void start_searchBlocked_stopsSource() {
            twoEngineersAndAJunior();
            jobsch.failOn("search java 1", new SourceBlockedException("jobs.ch search 'java' page 1: 429"));

            service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasRequests("search java 0", "search java 1");
        }

        @Test
        void start_textBlocked_stopsFetching() {
            twoEngineersAndAJunior();
            jobsch.failOn("text a1", new SourceBlockedException("jobs.ch text a1: 403"));

            List<String> runIds = service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts("a1");
            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks(RunMark.BLOCKED);
        }

        @Test
        void start_oneSourceBlocked_collectsOthers() {
            sourceConfigs.replace(
                    SourceConfigFixture.create().withId("swissdevjobs").build());
            jobsch.failOn("search java 0", new SourceBlockedException("jobs.ch search 'java' page 0: 429"));
            swissdevjobs
                    .withPages(
                            "java",
                            List.of(VacancyCardFixture.create()
                                    .withSource("swissdevjobs")
                                    .withExternalId("s1")
                                    .build()))
                    .withText("s1", "Java and Spring.");

            service().start(CollectCommand.ALL);

            assertThat(vacancies.findKnownExternalIds("swissdevjobs", List.of("s1")))
                    .containsExactly("s1");
        }

        @Test
        void start_unavailableTwice_retriesAndCollects() {
            jobsch.withPages("java", List.of(card("a1")))
                    .withText("a1", "Java and Spring.")
                    .failOn("search java 0", unavailable(), unavailable());

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasStatus(RunStatus.OK)
                    .hasCounters(new RunCounters(1, 1, 0, 1, 1, 4, 0, 0, 0, 0));
        }

        @Test
        void start_unavailableTwice_waitsGrowingDelays() {
            sourceConfigs.replace(
                    SourceConfigFixture.create().withId("jobsch").withPauseMs(0).build());
            jobsch.withPages("java", List.of(card("a1")))
                    .withText("a1", "Java and Spring.")
                    .failOn("search java 0", unavailable(), unavailable());

            service().start(CollectCommand.ALL);

            assertThat(sleeps).containsExactly(Duration.ofSeconds(5), Duration.ofSeconds(30));
        }

        @Test
        void start_searchUnavailableThreeTimes_failsRun() {
            jobsch.failOn("search java 0", unavailable(), unavailable(), unavailable());

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasFailedWith("jobs.ch answered 503");
        }

        @Test
        void start_textUnavailableThreeTimes_leavesRestForNextRun() {
            jobsch.withPages(
                            "java",
                            List.of(
                                    VacancyCardFixture.create()
                                            .withExternalId("a1")
                                            .withPostedAt(LocalDate.of(2026, 11, 13))
                                            .build(),
                                    VacancyCardFixture.create()
                                            .withExternalId("a2")
                                            .withPostedAt(LocalDate.of(2026, 11, 12))
                                            .build()))
                    .withText("a2", "Kotlin and Java.")
                    .failOn("text a1", unavailable(), unavailable(), unavailable());

            List<String> runIds = service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts("a1", "a1", "a1");
            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasStatus(RunStatus.OK)
                    .hasErrors("jobs.ch answered 503");
        }

        @Test
        void start_enabledSourceWithoutAdapter_writesNoRunForIt() {
            sourceConfigs.replace(
                    SourceConfigFixture.create().withId("linkedin").build());

            List<String> runIds = service().start(CollectCommand.ALL);

            assertThat(sourcesOf(runIds)).containsExactly("jobsch");
            assertThat(runs.findLastAttempt("linkedin")).isEmpty();
        }

        @Test
        void start_onlySourceHasNoAdapter_startsNothing() {
            sourceConfigs.replace(
                    SourceConfigFixture.create().withId("jobsch").disabled().build());
            sourceConfigs.replace(
                    SourceConfigFixture.create().withId("linkedin").build());

            List<String> runIds = service().start(CollectCommand.ALL);

            assertThat(runIds).isEmpty();
            assertThat(collectLock.held()).isFalse();
        }

        @Test
        void start_sourceWithoutAdapterGiven_throws() {
            sourceConfigs.replace(
                    SourceConfigFixture.create().withId("linkedin").build());
            CollectService service = service();

            assertThatThrownBy(() -> service.start(new CollectCommand("linkedin", false)))
                    .isInstanceOf(SourceWithoutAdapterException.class)
                    .hasMessage("Source 'linkedin' has no adapter in this server");
        }

        @Test
        void start_enabledSourceWithoutAdapter_collectsOthers() {
            sourceConfigs.replace(
                    SourceConfigFixture.create().withId("linkedin").build());
            jobsch.withPages("java", List.of(card("a1"))).withText("a1", "Java and Spring.");

            List<String> runIds = service().start(CollectCommand.ALL);

            RunAssert.assertThat(runs.get(runIds.getFirst()))
                    .hasSource("jobsch")
                    .hasStatus(RunStatus.OK);
        }
    }

    @Nested
    class Searches {

        @Test
        void start_keywordsAndLocations_searchesEachKeywordInEachLocation() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withKeywords("java", "kotlin")
                    .withLocations("Bern", "Zurich")
                    .build());

            service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch)
                    .hasRequests(
                            "search java@Bern 0",
                            "search java@Zurich 0",
                            "search kotlin@Bern 0",
                            "search kotlin@Zurich 0");
        }

        @Test
        void start_noLocations_searchesEachKeywordWithoutOne() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withKeywords("java", "kotlin")
                    .build());

            service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasRequests("search java 0", "search kotlin 0");
        }

        @Test
        void start_pageBudget_appliesToEachSearch() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withKeywords("java")
                    .withLocations("Bern", "Zurich")
                    .withPagesPerQuery(2)
                    .build());
            oneCardPerPage(5);

            service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch)
                    .hasSearched("java@Bern 0", "java@Bern 1", "java@Zurich 0", "java@Zurich 1");
        }
    }

    @Nested
    class Selection {

        @Test
        void start_disabledSource_isNotCollected() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("swissdevjobs")
                    .disabled()
                    .build());

            List<String> runIds = service().start(CollectCommand.ALL);

            assertThat(sourcesOf(runIds)).containsExactly("jobsch");
        }

        @Test
        void start_sourceGiven_collectsOnlyIt() {
            sourceConfigs.replace(
                    SourceConfigFixture.create().withId("swissdevjobs").build());

            List<String> runIds = service().start(new CollectCommand("swissdevjobs", false));

            assertThat(sourcesOf(runIds)).containsExactly("swissdevjobs");
            SourceRequestsAssert.assertThat(jobsch).hasNoRequests();
        }

        @Test
        void start_disabledSourceGiven_collectsIt() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("swissdevjobs")
                    .disabled()
                    .build());

            List<String> runIds = service().start(new CollectCommand("swissdevjobs", false));

            assertThat(sourcesOf(runIds)).containsExactly("swissdevjobs");
        }

        @Test
        void start_unknownSource_throws() {
            CollectService service = service();

            assertThatThrownBy(() -> service.start(new CollectCommand("indeed", false)))
                    .isInstanceOf(UnknownSourceException.class)
                    .hasMessage("Unknown source 'indeed'");
        }

        @Test
        void start_noSettings_throws() {
            settingsInUse = new FakeSettingsRepository();
            CollectService service = service();

            assertThatThrownBy(() -> service.start(CollectCommand.ALL))
                    .isInstanceOf(SettingsNotConfiguredException.class);
        }
    }

    @Nested
    class DryRun {

        @Test
        void start_dryRun_savesNothing() {
            twoEngineersAndAJunior();

            service().start(DRY_RUN);

            assertThat(vacancies.findKnownExternalIds("jobsch", List.of("a1", "a2", "a3")))
                    .isEmpty();
        }

        @Test
        void start_dryRun_downloadsNoText() {
            twoEngineersAndAJunior();

            service().start(DRY_RUN);

            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts();
        }

        @Test
        void start_dryRun_countsCards() {
            twoEngineersAndAJunior();

            List<String> runIds = service().start(DRY_RUN);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasCounters(new RunCounters(3, 3, 1, 0, 0, 2, 0, 0, 0, 0))
                    .extracting(Run::dryRun)
                    .isEqualTo(true);
        }

        @Test
        void start_dryRun_keepsLastSeenAt() {
            jobsch.withPages("java", List.of(card("a1"))).withText("a1", "Java and Spring.");
            service().start(CollectCommand.ALL);

            serviceAt(LATER).start(DRY_RUN);

            assertThat(vacancies.findByStatus(VacancyStatus.FETCHED))
                    .singleElement(VacancyAssert.VACANCY)
                    .firstSource()
                    .wasLastSeenAt(NOW);
        }

        @Test
        void start_dryRun_keepsTitleRejected() {
            vacancies.insert(Vacancy.discover(
                    VacancyCardFixture.create()
                            .withExternalId("a1")
                            .withRole("Java Developer")
                            .build(),
                    RULES,
                    null,
                    NOW));
            settings.replace(SettingsFixture.create()
                    .withTitleRules(new TitleRules(List.of("developer"), List.of(), List.of()))
                    .build());

            service().start(DRY_RUN);

            assertThat(vacancies.findByStatus(VacancyStatus.TITLE_REJECTED)).hasSize(1);
        }
    }

    @Nested
    class Journal {

        @Test
        void start_sourceKeepingAJournal_storesItWithTheRun() {
            SourceRequest refused = SourceRequestFixture.create().build();
            SourceRequest repeated = SourceRequestFixture.create()
                    .withN(2)
                    .withAttempt(2)
                    .answered(200, RequestOutcome.OK)
                    .build();
            jobsch.withJournal(refused, repeated);

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().isOk().hasJournal(refused, repeated);
        }

        @Test
        void start_sourceKeepingNoJournal_storesNone() {
            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().isOk().hasJournal();
        }
    }
}
