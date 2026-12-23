package io.github.akolpako.jobscrawler.application.collect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel;
import io.github.akolpako.jobscrawler.application.fake.ForwardingRunRepository;
import io.github.akolpako.jobscrawler.application.fake.QueuedExecutor;
import io.github.akolpako.jobscrawler.application.fake.SourceRequestsAssert;
import io.github.akolpako.jobscrawler.application.fake.StoredVacancies;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceThrottledException;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardReply;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class CollectServiceStopTest extends CollectHarness {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 14);
    private static final String LOGO = "https://media.jobs.ch/images/logo-1";

    private void stopTheCollection() {
        String launchId = runs.findByStatus(RunStatus.RUNNING).getFirst().launchId();
        service().stop(launchId);
    }

    private void stopInTheWaitAfter(int requests) {
        sleeper = slice -> {
            recordSlice(slice);
            if (jobsch.requests().size() == requests) {
                stopTheCollection();
            }
        };
    }

    private void bothSources() {
        sourceConfigs.replace(
                SourceConfigFixture.create().withId("swissdevjobs").build());
    }

    private RunsAssert collect() {
        return RunsAssert.assertThat(runsOf(service().start(CollectCommand.ALL)));
    }

    @Nested
    class WhileCollecting {

        @Test
        void stop_duringASearch_storesItsCardsAndSendsNothingMore() {
            oneCardPerPage(3);
            jobsch.during("search java 0", CollectServiceStopTest.this::stopTheCollection);

            collect()
                    .singleElement()
                    .isOk()
                    .hasMarks(RunMark.STOPPED)
                    .hasCounters(new RunCounters(1, 1, 0, 1, 0, 1, 0, 0, 0, 0, null));
            SourceRequestsAssert.assertThat(jobsch).hasRequests("search java 0");
        }

        @Test
        void stop_duringATextFetch_storesTheTextAndSendsNothingMore() {
            jobsch.withPages("java", List.of(card("a1"), card("a2")))
                    .withText("a1", "Java and Spring.")
                    .withText("a2", "Kotlin and Java.")
                    .during("text a1", CollectServiceStopTest.this::stopTheCollection);

            collect()
                    .singleElement()
                    .isOk()
                    .extracting(run -> run.counters().fetched())
                    .isEqualTo(1);
            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts("a1");
        }

        @Test
        void start_afterAStopDuringTheTexts_fetchesTheRest() {
            jobsch.withPages("java", List.of(card("a1"), card("a2")))
                    .withText("a1", "Java and Spring.")
                    .withText("a2", "Kotlin and Java.")
                    .during("text a1", CollectServiceStopTest.this::stopTheCollection);
            service().start(CollectCommand.ALL);

            serviceAt(LATER).start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts("a1", "a2");
        }

        @Test
        void stop_inTheTwoMinutesBeforeARepeat_endsTheWaitWithinOneSlice() {
            jobsch.withPages("java", List.of(card("a1")))
                    .withText("a1", "Java and Spring.")
                    .failOn("text a1", check(), check());
            stopInTheWaitAfter(3);

            collect().singleElement().isOk().hasMarks(RunMark.STOPPED);
            SourceRequestsAssert.assertThat(jobsch).hasRequests("search java 0", "text a1", "text a1");
            assertThat(sleeps).last().isEqualTo(PoliteCaller.SLICE);
        }

        private static SourceThrottledException check() {
            return new SourceThrottledException("text a1: HTTP 429", List.of("Content-Type"));
        }

        @Test
        void stop_duringTheLastSearch_closesNothingAndChecksNothing() {
            Vacancy unseen =
                    StoredVacancies.store(vacancies, VacancyFixture.create().discovered());
            Vacancy rated = StoredVacancies.store(
                    vacancies, VacancyFixture.create().withId("vacancy-2").rated(Band.GREEN, 1));
            searchedDailyFor(31);
            jobsch.during("search java 0", CollectServiceStopTest.this::stopTheCollection);

            serviceAt(NOW.plus(Duration.ofDays(32))).start(CollectCommand.ALL);

            VacancyAssert.assertThat(vacancies.get(unseen)).hasStatus(VacancyStatus.DISCOVERED);
            VacancyAssert.assertThat(vacancies.get(rated)).hasStatus(VacancyStatus.NEW);
            SourceRequestsAssert.assertThat(jobsch).hasRequests("search java 0");
        }

        private void searchedDailyFor(int days) {
            IntStream.rangeClosed(1, days)
                    .mapToObj(day -> NOW.plus(Duration.ofDays(day)))
                    .forEach(startedAt -> runs.insert(RunFixture.collect()
                            .startedAt(startedAt)
                            .succeeded()
                            .build()));
        }

        @Test
        void stop_duringATextFetch_downloadsNoLogo() {
            jobsch.withPages(
                            "java",
                            List.of(VacancyCardFixture.create()
                                    .withExternalId("a1")
                                    .withLogoUrl(LOGO)
                                    .build()))
                    .withText("a1", "Java and Spring.")
                    .during("text a1", CollectServiceStopTest.this::stopTheCollection);
            logoDownloader.withPicture(LOGO);

            service().start(CollectCommand.ALL);

            assertThat(logoDownloader.asked()).isEmpty();
        }

        @Test
        void stop_firstSourceSearching_leavesTheSecondUnasked() {
            bothSources();
            jobsch.during("search java 0", CollectServiceStopTest.this::stopTheCollection);

            List<String> runIds = service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(swissdevjobs).hasNoRequests();
            RunsAssert.assertThat(runsOf(runIds)).last().isOk().hasMarks(RunMark.STOPPED, RunMark.SKIPPED);
        }

        @Test
        void stop_midway_freesTheLock() {
            jobsch.during("search java 0", CollectServiceStopTest.this::stopTheCollection);

            service().start(CollectCommand.ALL);

            assertThat(collectLock.held()).isFalse();
        }

        @Test
        void stop_midway_givesBackTheUnsentRequests() {
            oneCardPerPage(3);
            jobsch.during("search java 0", CollectServiceStopTest.this::stopTheCollection);

            service().start(CollectCommand.ALL);

            assertThat(budget.reserved("jobsch", TODAY)).isEqualTo(1);
        }

        @Test
        void stop_whileTheSiteBlocks_keepsTheBlockAndItsCooldown() {
            jobsch.during("search java 0", CollectServiceStopTest.this::stopTheCollection)
                    .failOn("search java 0", new SourceBlockedException("jobs.ch search 'java' page 0: HTTP 429"));

            collect().singleElement().hasMarks(RunMark.BLOCKED, RunMark.STOPPED);
            RunsAssert.assertThat(
                            runsOf(serviceAt(NOW.plus(Duration.ofHours(2))).start(CollectCommand.ALL)))
                    .singleElement()
                    .hasMarks(RunMark.SKIPPED);
        }

        @Test
        void stop_whileTheCollectionBreaks_staysFailed() {
            jobsch.during("search java 0", CollectServiceStopTest.this::stopTheCollection)
                    .failOn("search java 0", new IllegalStateException("database went away"));

            collect().singleElement().hasStatus(RunStatus.FAILED).hasMarks();
        }

        @Test
        void stop_duringTheLastWrite_endsStopped() {
            journal = new StopsAsTheRunEnds(runs);

            collect().singleElement().isOk().hasMarks(RunMark.STOPPED);
        }

        @Test
        void start_afterAStoppedRun_searchesFromTheLastCompleteSearch() {
            service().start(CollectCommand.ALL);
            jobsch.during("search java 0", CollectServiceStopTest.this::stopTheCollection);
            serviceAt(LATER).start(CollectCommand.ALL);
            Duration fromTheCompleteSearch = jobsch.searchPeriods().getLast().plus(Duration.ofDays(1));

            serviceAt(LATER.plus(Duration.ofDays(1))).start(CollectCommand.ALL);

            assertThat(jobsch.searchPeriods()).last().isEqualTo(fromTheCompleteSearch);
        }
    }

    @Nested
    class CardCheck {

        @BeforeEach
        void switchTheCardCheckOn() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withCardCheck()
                    .build());
            criteria.insert(CriteriaFixture.create().firstVersion(NOW));
            catalog.offers(List.of(OfferedModelFixture.of(ModelTableFixture.HAIKU, "Claude Haiku 5.5", "haiku")
                    .build()));
            keys.save(ModelKeyFixture.create().build());
            jobsch.withPages(
                    "java", IntStream.range(0, 100).mapToObj(n -> card("a" + n)).toList());
        }

        @Test
        void stop_duringASearch_asksNoModel() {
            jobsch.during("search java 0", CollectServiceStopTest.this::stopTheCollection);

            service().start(CollectCommand.ALL);

            assertThat(model.cardCalls()).isEmpty();
        }

        @Test
        void stop_duringABatch_sendsNoOtherBatchAndNoText() {
            model.thenScreens(this::stoppedMeanwhile);

            collect().singleElement().isOk().hasMarks(RunMark.STOPPED);
            assertThat(model.cardCalls()).hasSize(1);
            SourceRequestsAssert.assertThat(jobsch).hasRequests("search java 0");
        }

        private CardReply stoppedMeanwhile(CardCall call) {
            stopTheCollection();
            return FakeEvaluationModel.downloadingAll(call);
        }
    }

    @Nested
    class BeforeTheFirstRequest {

        private final QueuedExecutor queued = new QueuedExecutor();

        @BeforeEach
        void queueTheCollection() {
            bothSources();
            executor = queued;
        }

        @Test
        void stop_nothingSentYet_endsEverySourceSkippedAndStopped() {
            List<String> runIds = service().start(CollectCommand.ALL);

            stopTheCollection();
            queued.runAll();

            SourceRequestsAssert.assertThat(jobsch).hasNoRequests();
            SourceRequestsAssert.assertThat(swissdevjobs).hasNoRequests();
            assertThat(runsOf(runIds))
                    .hasSize(2)
                    .allSatisfy(run -> RunAssert.assertThat(run).isOk().hasMarks(RunMark.STOPPED, RunMark.SKIPPED));
        }

        @Test
        void start_afterAStopBeforeTheFirstRequest_isNotHeldOff() {
            service().start(CollectCommand.ALL);
            stopTheCollection();
            queued.runAll();

            service().start(CollectCommand.ALL);
            queued.runAll();

            SourceRequestsAssert.assertThat(jobsch).hasRequests("search java 0");
        }

        @Test
        void stop_secondPress_answersTheSameLaunch() {
            service().start(CollectCommand.ALL);
            stopTheCollection();
            Run asked = runs.findByStatus(RunStatus.RUNNING).getFirst();

            Optional<List<Run>> launch = service().stop(asked.launchId());

            assertThat(launch)
                    .get()
                    .asInstanceOf(InstanceOfAssertFactories.list(Run.class))
                    .hasSize(2)
                    .allSatisfy(run -> RunAssert.assertThat(run).isCollecting(true));
            assertThat(runs.get(asked.id()).version()).isEqualTo(asked.version());
        }
    }

    @Test
    void stop_unknownLaunch_isEmpty() {
        assertThat(service().stop("launch-9")).isEmpty();
    }

    @Test
    void stop_endedLaunch_isRefused() {
        runs.insert(RunFixture.collect().succeeded().build());
        CollectService service = service();

        assertThatThrownBy(() -> service.stop("launch-1"))
                .isInstanceOf(IllegalTransitionException.class)
                .hasMessage("Launch launch-1 is not running any more");
    }

    @Test
    void stop_oldRunWithoutLaunch_countsAsEnded() {
        Run old = runs.insert(RunFixture.collect().withoutLaunch().build());
        CollectService service = service();

        assertThatThrownBy(() -> service.stop(old.id())).isInstanceOf(IllegalTransitionException.class);
    }

    private final class StopsAsTheRunEnds extends ForwardingRunRepository {

        private StopsAsTheRunEnds(RunRepository delegate) {
            super(delegate);
        }

        @Override
        public Run update(Run run) {
            if (run.status() == RunStatus.OK && !runs.isStopRequested(run.id())) {
                Run stored = runs.get(run.id());
                stored.requestStop();
                runs.update(stored);
            }
            return super.update(run);
        }
    }
}
