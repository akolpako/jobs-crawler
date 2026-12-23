package io.github.akolpako.jobscrawler.application.collect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import io.github.akolpako.jobscrawler.application.fake.ForwardingRunRepository;
import io.github.akolpako.jobscrawler.application.fake.QueuedExecutor;
import io.github.akolpako.jobscrawler.application.fake.SourceRequestsAssert;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.run.NextRun;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CollectServiceScheduleTest extends CollectHarness {

    private static final Instant HALF_HOUR_LATER = NOW.plus(Duration.ofMinutes(30));
    private static final Instant HOUR_LATER = NOW.plus(Duration.ofMinutes(60));

    private void hourInterval() {
        sourceConfigs.replace(SourceConfigFixture.create()
                .withId("jobsch")
                .withMinIntervalMinutes(60)
                .build());
        jobsch.withPages("java", List.of(card("a1")));
    }

    private static CollectCommand forced(@Nullable String source, boolean dryRun) {
        return new CollectCommand(source, dryRun, RunTrigger.MANUAL, true);
    }

    @Nested
    class Scheduled {

        private static final Instant DUE = Instant.parse("2026-11-15T06:00:00Z");

        @Test
        void startScheduled_nothingSinceDue_collectsWithScheduleTrigger() {
            Optional<List<String>> runIds = serviceAt(DUE.plusSeconds(1)).startScheduled(DUE);

            assertThat(runIds)
                    .get()
                    .extracting(ids -> runs.get(ids.getFirst()).trigger())
                    .isEqualTo(RunTrigger.SCHEDULE);
        }

        @Test
        void startScheduled_collectionStartedJustBeforeDue_startsNothing() {
            runs.insert(RunFixture.collect()
                    .startedAt(DUE.minusSeconds(30))
                    .succeeded()
                    .build());

            Optional<List<String>> runIds = serviceAt(DUE.plusSeconds(1)).startScheduled(DUE);

            assertThat(runIds).isEmpty();
            assertThat(runs.findRecent(new Paging(0, 10)).total()).isEqualTo(1);
        }

        @Test
        void startScheduled_collectionStartedLongBeforeDue_collects() {
            runs.insert(RunFixture.collect()
                    .startedAt(DUE.minus(Duration.ofMinutes(2)))
                    .succeeded()
                    .build());

            Optional<List<String>> runIds = serviceAt(DUE.plusSeconds(1)).startScheduled(DUE);

            assertThat(runIds).isPresent();
        }

        @Test
        void startScheduled_collectionRunning_startsNothing() {
            List<Runnable> held = new ArrayList<>();
            executor = held::add;
            serviceAt(DUE).start(CollectCommand.ALL);

            Optional<List<String>> runIds = serviceAt(DUE.plusSeconds(1)).startScheduled(DUE);

            assertThat(runIds).isEmpty();
        }

        @Test
        void startScheduled_nothingStarted_releasesLock() {
            runs.insert(RunFixture.collect().startedAt(DUE).succeeded().build());

            serviceAt(DUE.plusSeconds(1)).startScheduled(DUE);

            assertThat(collectLock.tryAcquire()).isPresent();
        }

        @Test
        void startScheduled_collectionOfTheMomentStopped_startsNothing() {
            QueuedExecutor queued = new QueuedExecutor();
            executor = queued;
            stopTheLaunchOf(serviceAt(DUE.plusSeconds(1)).startScheduled(DUE).orElseThrow());
            queued.runAll();

            Optional<List<String>> runIds = serviceAt(DUE.plusSeconds(30)).startScheduled(DUE);

            assertThat(runIds).isEmpty();
        }

        @Test
        void startAfterDowntime_collectionStoppedBeforeItsFirstRequest_startsNothing() {
            collectedLongAgo();
            QueuedExecutor queued = new QueuedExecutor();
            executor = queued;
            stopTheLaunchOf(serviceAt(LATER).start(CollectCommand.ALL));
            queued.runAll();

            Optional<List<String>> runIds =
                    serviceAt(LATER.plus(Duration.ofMinutes(5))).startAfterDowntime();

            assertThat(runIds).isEmpty();
        }

        @Test
        void startAfterDowntime_serverDiedWhileStopping_startsNothing() {
            collectedLongAgo();
            Run stopping = runs.insert(RunFixture.collect()
                    .startedAt(LATER)
                    .withRequests(3)
                    .stopRequested()
                    .build());
            serviceAt(LATER.plus(Duration.ofMinutes(4))).failInterruptedRuns();

            Optional<List<String>> runIds =
                    serviceAt(LATER.plus(Duration.ofMinutes(5))).startAfterDowntime();

            assertThat(runIds).isEmpty();
            RunAssert.assertThat(runs.get(stopping.id())).isOk().hasMarks(RunMark.STOPPED);
        }

        private void stopTheLaunchOf(List<String> runIds) {
            service().stop(runs.get(runIds.getFirst()).launchId());
        }

        private void collectedLongAgo() {
            runs.insert(RunFixture.collect()
                    .startedAt(LATER.minus(Duration.ofHours(50)))
                    .succeeded()
                    .build());
        }

        @Test
        void startAfterDowntime_neverCollected_startsNothing() {
            Optional<List<String>> runIds = serviceAt(LATER).startAfterDowntime();

            assertThat(runIds).isEmpty();
        }

        @Test
        void startAfterDowntime_collectedWithinDay_startsNothing() {
            runs.insert(RunFixture.collect()
                    .startedAt(LATER.minus(Duration.ofHours(23)))
                    .succeeded()
                    .build());

            Optional<List<String>> runIds = serviceAt(LATER).startAfterDowntime();

            assertThat(runIds).isEmpty();
        }

        @Test
        void startAfterDowntime_lastCollectedOverDayAgo_collectsWithStartupTrigger() {
            runs.insert(RunFixture.collect()
                    .startedAt(LATER.minus(Duration.ofHours(25)))
                    .succeeded()
                    .build());

            Optional<List<String>> runIds = serviceAt(LATER).startAfterDowntime();

            assertThat(runIds)
                    .get()
                    .extracting(ids -> runs.get(ids.getFirst()).trigger())
                    .isEqualTo(RunTrigger.STARTUP);
        }

        @Test
        void startAfterDowntime_onlyFailedRunsWithinDay_collects() {
            runs.insert(RunFixture.collect()
                    .startedAt(LATER.minus(Duration.ofHours(25)))
                    .succeeded()
                    .build());
            runs.insert(RunFixture.collect()
                    .startedAt(LATER.minus(Duration.ofHours(2)))
                    .failedAt(LATER.minus(Duration.ofHours(2)), "jobs.ch answered 503")
                    .build());

            Optional<List<String>> runIds = serviceAt(LATER).startAfterDowntime();

            assertThat(runIds).isPresent();
        }

        @ParameterizedTest
        @ValueSource(ints = {13, 25 * 60})
        void startAfterDowntime_onlyDryRun_startsNothing(int minutesAgo) {
            runs.insert(RunFixture.collect()
                    .dryRun()
                    .startedAt(LATER.minus(Duration.ofMinutes(minutesAgo)))
                    .succeeded()
                    .build());

            Optional<List<String>> runIds = serviceAt(LATER).startAfterDowntime();

            assertThat(runIds).isEmpty();
        }

        @Test
        void startAfterDowntime_onlyFailedAndBlockedRuns_startsNothing() {
            runs.insert(RunFixture.collect()
                    .startedAt(LATER.minus(Duration.ofHours(50)))
                    .failedAt(LATER.minus(Duration.ofHours(50)), "jobs.ch answered 503")
                    .build());
            runs.insert(RunFixture.collect()
                    .startedAt(LATER.minus(Duration.ofHours(25)))
                    .withMarks(RunMark.BLOCKED)
                    .succeeded()
                    .build());

            Optional<List<String>> runIds = serviceAt(LATER).startAfterDowntime();

            assertThat(runIds).isEmpty();
        }

        @Test
        void startAfterDowntime_dryRunTodayAfterOldCollection_collects() {
            runs.insert(RunFixture.collect()
                    .startedAt(LATER.minus(Duration.ofHours(25)))
                    .succeeded()
                    .build());
            runs.insert(RunFixture.collect()
                    .dryRun()
                    .startedAt(LATER.minus(Duration.ofHours(2)))
                    .succeeded()
                    .build());

            Optional<List<String>> runIds = serviceAt(LATER).startAfterDowntime();

            assertThat(runIds).isPresent();
        }

        @Test
        void startAfterDowntime_blockedRunTodayAfterOldCollection_collects() {
            runs.insert(RunFixture.collect()
                    .startedAt(LATER.minus(Duration.ofHours(25)))
                    .succeeded()
                    .build());
            runs.insert(RunFixture.collect()
                    .startedAt(LATER.minus(Duration.ofHours(2)))
                    .withMarks(RunMark.BLOCKED)
                    .succeeded()
                    .build());

            Optional<List<String>> runIds = serviceAt(LATER).startAfterDowntime();

            assertThat(runIds).isPresent();
        }

        @Test
        void startAfterDowntime_otherInstanceStartedThisMinute_startsNothing() {
            runs.insert(RunFixture.collect()
                    .startedAt(LATER.minus(Duration.ofHours(25)))
                    .succeeded()
                    .build());
            serviceAt(LATER.minusSeconds(20)).startAfterDowntime();

            Optional<List<String>> runIds = serviceAt(LATER).startAfterDowntime();

            assertThat(runIds).isEmpty();
        }
    }

    @Nested
    class Cooldown {

        @BeforeEach
        void oneRunPerHour() {
            hourInterval();
        }

        @Test
        void start_withinInterval_sendsNoRequest() {
            service().start(CollectCommand.ALL);

            serviceAt(HALF_HOUR_LATER).start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasRequests("search java 0", "text a1");
        }

        @Test
        void start_withinInterval_failsRunMarkedSkipped() {
            service().start(CollectCommand.ALL);

            List<String> runIds = serviceAt(HALF_HOUR_LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasMarks(RunMark.SKIPPED)
                    .hasFailedWith("The previous run of jobsch site started less than 1 hour ago, the source is"
                            + " skipped; the next run is allowed from 2026-11-14T08:59:30Z")
                    .wasPaused(new NextRun.Interval(Instant.parse("2026-11-14T08:59:30Z")), 60);
        }

        @ParameterizedTest
        @CsvSource({"90, 90 minutes", "120, 2 hours", "1, 1 minute"})
        void start_withinInterval_namesItsLength(int minutes, String length) {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withMinIntervalMinutes(minutes)
                    .build());
            service().start(CollectCommand.ALL);

            List<String> runIds = service().start(CollectCommand.ALL);

            assertThat(runs.get(runIds.getFirst()).errors())
                    .singleElement()
                    .asString()
                    .contains("started less than " + length + " ago,");
        }

        @ParameterizedTest
        @ValueSource(booleans = {false, true})
        void start_forcedWithinInterval_collects(boolean dryRun) {
            service().start(CollectCommand.ALL);

            List<String> runIds = serviceAt(HALF_HOUR_LATER).start(forced(null, dryRun));

            RunsAssert.assertThat(runsOf(runIds)).singleElement().isOk().hasMarks();
        }

        @Test
        void start_afterForcedRun_countsTheIntervalFromIt() {
            service().start(CollectCommand.ALL);
            serviceAt(HALF_HOUR_LATER).start(forced("jobsch", false));

            List<String> runIds = serviceAt(HOUR_LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .wasPaused(new NextRun.Interval(Instant.parse("2026-11-14T09:29:30Z")), 60);
        }

        @Test
        void start_forcedWithSpentBudget_sendsNoRequest() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withMinIntervalMinutes(60)
                    .withRequestsPerDay(1)
                    .build());
            service().start(CollectCommand.ALL);

            serviceAt(HALF_HOUR_LATER).start(forced("jobsch", false));

            SourceRequestsAssert.assertThat(jobsch).hasRequests("search java 0");
        }

        @Test
        void start_aFewSecondsBeforeInterval_collects() {
            service().start(CollectCommand.ALL);

            List<String> runIds = serviceAt(HOUR_LATER.minusSeconds(5)).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasStatus(RunStatus.OK);
        }

        @Test
        void start_beforeSlackOfInterval_isHeldOff() {
            service().start(CollectCommand.ALL);

            List<String> runIds = serviceAt(HOUR_LATER.minusSeconds(31)).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks(RunMark.SKIPPED);
        }

        @Test
        void start_afterInterval_collects() {
            service().start(CollectCommand.ALL);

            List<String> runIds = serviceAt(HOUR_LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasStatus(RunStatus.OK);
        }

        @Test
        void start_afterFailedRun_isHeldOff() {
            jobsch.failOn("search java 0", new IllegalStateException("database went away"));
            service().start(CollectCommand.ALL);

            List<String> runIds = serviceAt(HALF_HOUR_LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks(RunMark.SKIPPED);
        }

        @Test
        void start_afterInterruptedRun_isHeldOff() {
            runs.insert(RunFixture.collect().startedAt(NOW).build());
            serviceAt(HALF_HOUR_LATER).failInterruptedRuns();

            List<String> runIds = serviceAt(HALF_HOUR_LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks(RunMark.SKIPPED);
        }

        @Test
        void start_afterDryRun_isHeldOff() {
            service().start(new CollectCommand(null, true));

            List<String> runIds = serviceAt(HALF_HOUR_LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks(RunMark.SKIPPED);
        }

        @Test
        void start_sourceGiven_isHeldOffToo() {
            service().start(CollectCommand.ALL);

            List<String> runIds = serviceAt(HALF_HOUR_LATER).start(new CollectCommand("jobsch", false));

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks(RunMark.SKIPPED);
        }

        @Test
        void start_afterSkippedRun_countsFromLastRunThatSentRequests() {
            service().start(CollectCommand.ALL);
            serviceAt(HALF_HOUR_LATER).start(CollectCommand.ALL);

            List<String> runIds = serviceAt(HOUR_LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasStatus(RunStatus.OK);
        }

        @Test
        void start_oneSourceWithinInterval_collectsOthers() {
            service().start(CollectCommand.ALL);
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("swissdevjobs")
                    .withMinIntervalMinutes(60)
                    .build());

            List<String> runIds = serviceAt(HALF_HOUR_LATER).start(CollectCommand.ALL);

            assertThat(runIds)
                    .extracting(id -> runs.get(id).source(), id -> runs.get(id).status())
                    .containsExactly(tuple("jobsch", RunStatus.FAILED), tuple("swissdevjobs", RunStatus.OK));
        }

        @Test
        void start_zeroInterval_collectsEveryTime() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withMinIntervalMinutes(0)
                    .build());
            service().start(CollectCommand.ALL);

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasStatus(RunStatus.OK);
        }
    }

    @Nested
    class AfterBlock {

        private static final Instant TWO_HOURS_LATER = NOW.plus(Duration.ofHours(2));
        private static final Instant SIX_HOURS_LATER = NOW.plus(Duration.ofHours(6));

        @BeforeEach
        void blockedOnce() {
            hourInterval();
            jobsch.failOn("search java 0", new SourceBlockedException("jobs.ch search 'java' page 0: HTTP 429"));
            service().start(CollectCommand.ALL);
        }

        @Test
        void start_withinCooldown_sendsNoRequest() {
            serviceAt(TWO_HOURS_LATER).start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasRequests("search java 0");
        }

        @Test
        void start_withinCooldown_failsRunMarkedSkippedWithTheBlocks() {
            List<String> runIds = serviceAt(TWO_HOURS_LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasMarks(RunMark.SKIPPED)
                    .hasFailedWith("jobsch site blocked the last 1 attempt, the source is cooling down and skipped;"
                            + " the next run is allowed from 2026-11-14T13:59:30Z")
                    .wasPaused(new NextRun.Blocked(Instant.parse("2026-11-14T13:59:30Z"), 1, 1), 60);
        }

        @Test
        void start_forcedWithinCooldown_sendsRequests() {
            serviceAt(TWO_HOURS_LATER).start(forced("jobsch", false));

            SourceRequestsAssert.assertThat(jobsch).hasRequests("search java 0", "search java 0", "text a1");
        }

        @Test
        void start_forcedRunBlockedAgain_coolsDownForTwoBlocksInARow() {
            jobsch.failOn("search java 0", new SourceBlockedException("jobs.ch search 'java' page 0: HTTP 429"));
            serviceAt(TWO_HOURS_LATER).start(forced("jobsch", false));

            List<String> runIds = serviceAt(SIX_HOURS_LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .wasPaused(new NextRun.Blocked(Instant.parse("2026-11-14T21:59:30Z"), 2, 1), 60);
        }

        @Test
        void start_dryRunWithinCooldown_isHeldOffToo() {
            List<String> runIds = serviceAt(TWO_HOURS_LATER).start(new CollectCommand("jobsch", true));

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks(RunMark.SKIPPED);
        }

        @Test
        void start_zeroIntervalWithinCooldown_isHeldOffToo() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withMinIntervalMinutes(0)
                    .build());

            List<String> runIds = serviceAt(TWO_HOURS_LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks(RunMark.SKIPPED);
        }

        @Test
        void start_afterCooldown_collects() {
            List<String> runIds = serviceAt(SIX_HOURS_LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().isOk().hasMarks();
        }

        @Test
        void start_blockedTwiceInARow_coolsDownTwelveHours() {
            jobsch.failOn("search java 0", new SourceBlockedException("jobs.ch search 'java' page 0: HTTP 429"));
            serviceAt(SIX_HOURS_LATER).start(CollectCommand.ALL);

            List<String> runIds =
                    serviceAt(SIX_HOURS_LATER.plus(Duration.ofHours(11))).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasFailedWith("jobsch site blocked the last 2 attempts in a row, the source is cooling down and"
                            + " skipped; the next run is allowed from 2026-11-15T01:59:30Z");
        }
    }

    @Nested
    class BlockWithRetryAfter {

        private static final Instant RETRY_AFTER = NOW.plus(Duration.ofHours(10));

        @BeforeEach
        void blockedWithRetryAfter() {
            hourInterval();
            jobsch.failOn(
                    "search java 0", new SourceBlockedException("jobs.ch search 'java' page 0: HTTP 429", RETRY_AFTER));
        }

        @Test
        void start_blockedWithRetryAfter_storesIt() {
            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasMarks(RunMark.BLOCKED)
                    .hasRetryAfter(RETRY_AFTER);
        }

        @Test
        void start_afterTheStepBeforeRetryAfter_isHeldOff() {
            service().start(CollectCommand.ALL);

            List<String> runIds = serviceAt(NOW.plus(Duration.ofHours(8))).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks(RunMark.SKIPPED);
        }
    }

    @Nested
    class RunsWithoutRequests {

        private static final Executor REJECTING = task -> {
            throw new RejectedExecutionException("queue full");
        };

        @Test
        void start_nothingToAskFor_endsOkMarkedSkipped() {
            sourceConfigs.replace(
                    SourceConfigFixture.create().withId("jobsch").withKeywords().build());

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasStatus(RunStatus.OK)
                    .hasMarks(RunMark.SKIPPED);
        }

        @Test
        void start_afterRunWithoutRequests_isNotHeldOff() {
            sourceConfigs.replace(
                    SourceConfigFixture.create().withId("jobsch").withKeywords().build());
            service().start(CollectCommand.ALL);
            hourInterval();

            List<String> runIds = serviceAt(HALF_HOUR_LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasStatus(RunStatus.OK)
                    .hasMarks();
        }

        @Test
        void start_executorRejects_failsRunMarkedSkipped() {
            executor = REJECTING;

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasMarks(RunMark.SKIPPED)
                    .hasFailedWith("The executor did not take the collection:"
                            + " java.util.concurrent.RejectedExecutionException: queue full");
        }

        @Test
        void start_afterRejectedRun_isNotHeldOff() {
            hourInterval();
            executor = REJECTING;
            service().start(CollectCommand.ALL);
            executor = DIRECT;

            List<String> runIds = serviceAt(HALF_HOUR_LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasStatus(RunStatus.OK);
        }

        @Test
        void start_storingSecondRunFails_throwsIt() {
            sourceConfigs.replace(
                    SourceConfigFixture.create().withId("swissdevjobs").build());
            journal = new DatabaseGoesAwayDuringStart(runs, 2, false);
            CollectService service = service();

            assertThatThrownBy(() -> service.start(CollectCommand.ALL))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("database went away");
        }

        @Test
        void start_storingSecondRunFails_endsFirstRunFailedSkipped() {
            sourceConfigs.replace(
                    SourceConfigFixture.create().withId("swissdevjobs").build());
            journal = new DatabaseGoesAwayDuringStart(runs, 2, false);
            CollectService service = service();

            assertThatThrownBy(() -> service.start(CollectCommand.ALL)).isInstanceOf(IllegalStateException.class);

            RunsAssert.assertThat(runs.findByStatus(RunStatus.FAILED))
                    .singleElement()
                    .hasSource("jobsch")
                    .hasMarks(RunMark.SKIPPED)
                    .hasErrors("The collection did not start: java.lang.IllegalStateException: database went away");
        }

        @Test
        void start_storingSecondRunFails_sendsNoRequest() {
            sourceConfigs.replace(
                    SourceConfigFixture.create().withId("swissdevjobs").build());
            journal = new DatabaseGoesAwayDuringStart(runs, 2, false);
            CollectService service = service();

            assertThatThrownBy(() -> service.start(CollectCommand.ALL)).isInstanceOf(IllegalStateException.class);

            SourceRequestsAssert.assertThat(jobsch).hasNoRequests();
        }

        @Test
        void start_endingRunsFailsToo_throwsOriginalWithSuppressed() {
            sourceConfigs.replace(
                    SourceConfigFixture.create().withId("swissdevjobs").build());
            journal = new DatabaseGoesAwayDuringStart(runs, 2, true);
            CollectService service = service();

            assertThatThrownBy(() -> service.start(CollectCommand.ALL))
                    .hasMessage("database went away")
                    .satisfies(e -> assertThat(e.getSuppressed())
                            .extracting(Throwable::getMessage)
                            .containsExactly("cannot update"));
        }
    }

    private static final class DatabaseGoesAwayDuringStart extends ForwardingRunRepository {

        private final int failingInsert;
        private final boolean failUpdates;
        private int inserts;

        DatabaseGoesAwayDuringStart(RunRepository delegate, int failingInsert, boolean failUpdates) {
            super(delegate);
            this.failingInsert = failingInsert;
            this.failUpdates = failUpdates;
        }

        @Override
        public Run insert(Run run) {
            if (++inserts == failingInsert) {
                throw new IllegalStateException("database went away");
            }
            return super.insert(run);
        }

        @Override
        public Run update(Run run) {
            if (failUpdates) {
                throw new IllegalStateException("cannot update");
            }
            return super.update(run);
        }
    }
}
