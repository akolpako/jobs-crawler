package io.github.akolpako.jobscrawler.application.collect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.QueuedExecutor;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class CollectServiceOneAtATimeTest extends CollectHarness {

    @Nested
    class OneAtATime {

        private final QueuedExecutor queued = new QueuedExecutor();

        @Test
        void start_returns_beforeSourcesAreCollected() {
            executor = queued;

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasStatus(RunStatus.RUNNING);
        }

        @Test
        void start_whileCollectionRuns_throwsWithItsRunIds() {
            executor = queued;
            CollectService service = service();
            List<String> running = service.start(CollectCommand.ALL);

            assertThatThrownBy(() -> service.start(CollectCommand.ALL))
                    .isInstanceOfSatisfying(
                            CollectionInProgressException.class,
                            e -> assertThat(e.runIds()).isEqualTo(running));
        }

        @Test
        void start_afterCollectionFinished_starts() {
            executor = queued;
            CollectService service = service();
            service.start(CollectCommand.ALL);
            queued.runAll();

            List<String> runIds = service.start(CollectCommand.ALL);

            assertThat(runIds).hasSize(1);
        }

        @Test
        void start_whileOtherInstanceCollects_throwsWithItsRunIds() {
            sourceConfigs.replace(
                    SourceConfigFixture.create().withId("swissdevjobs").build());
            executor = queued;
            List<String> running = service().start(new CollectCommand("jobsch", false));

            assertThatThrownBy(() -> service().start(new CollectCommand("swissdevjobs", false)))
                    .isInstanceOfSatisfying(
                            CollectionInProgressException.class,
                            e -> assertThat(e.runIds()).isEqualTo(running));
        }

        @Test
        void start_collecting_holdsLock() {
            executor = queued;

            service().start(CollectCommand.ALL);

            assertThat(collectLock.held()).isTrue();
        }

        @Test
        void start_lastSourceFinished_releasesLock() {
            sourceConfigs.replace(
                    SourceConfigFixture.create().withId("swissdevjobs").build());
            executor = queued;
            service().start(CollectCommand.ALL);

            queued.runAll();

            assertThat(collectLock.held()).isFalse();
        }

        @Test
        void start_sourceFailed_releasesLock() {
            jobsch.failOn("search java 0", new IllegalStateException("database went away"));

            service().start(CollectCommand.ALL);

            assertThat(collectLock.held()).isFalse();
        }

        @Test
        void start_noSettings_releasesLock() {
            settingsInUse = new FakeSettingsRepository();
            CollectService service = service();

            catchThrowable(() -> service.start(CollectCommand.ALL));

            assertThat(collectLock.held()).isFalse();
        }

        @Test
        void start_executorRejects_releasesLock() {
            Executor rejecting = task -> {
                throw new RejectedExecutionException("shutting down");
            };

            executor = rejecting;

            service().start(CollectCommand.ALL);

            assertThat(collectLock.held()).isFalse();
        }

        @Test
        void start_everySourceSkipped_releasesLock() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withMinIntervalMinutes(60)
                    .build());
            service().start(CollectCommand.ALL);

            serviceAt(NOW.plusSeconds(60)).start(CollectCommand.ALL);

            assertThat(collectLock.held()).isFalse();
        }

        @Test
        void start_runLeftRunningByStoppedInstance_failsIt() {
            Run stale = runs.insert(
                    RunFixture.collect().startedAt(NOW.minusSeconds(7200)).build());

            executor = queued;

            service().start(CollectCommand.ALL);

            RunAssert.assertThat(runs.get(stale.id())).hasFailedWith(CollectService.INTERRUPTED);
        }

        @Test
        void start_runClosedByOtherInstance_stopsWithoutWriting() {
            executor = queued;
            List<String> runIds = service().start(CollectCommand.ALL);
            collectLock.expire();
            serviceAt(LATER).failInterruptedRuns();

            queued.runAll();

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasFailedWith(CollectService.INTERRUPTED);
        }

        @Test
        void start_afterCollectionFailed_starts() {
            jobsch.failOn("search java 0", new IllegalStateException("database went away"));
            executor = queued;
            CollectService service = service();
            service.start(CollectCommand.ALL);
            queued.runAll();

            List<String> runIds = service.start(CollectCommand.ALL);

            assertThat(runIds).hasSize(1);
        }
    }

    @Nested
    class InterruptedRuns {

        @Test
        void failInterruptedRuns_runningRun_failsIt() {
            Run stale = runs.insert(RunFixture.collect().startedAt(NOW).build());

            serviceAt(LATER).failInterruptedRuns();

            RunAssert.assertThat(runs.get(stale.id()))
                    .hasFailedWith(CollectService.INTERRUPTED)
                    .hasFinishedAt(LATER);
        }

        @Test
        void failInterruptedRuns_runningAndFinished_countsRunning() {
            runs.insert(RunFixture.collect().startedAt(NOW).build());
            runs.insert(RunFixture.collect()
                    .withSource("linkedin")
                    .startedAt(NOW)
                    .succeededAt(NOW)
                    .build());

            int failed = serviceAt(LATER).failInterruptedRuns();

            assertThat(failed).isEqualTo(1);
        }

        @Test
        void failInterruptedRuns_lockHeldElsewhere_keepsRunningRuns() {
            Run running = runs.insert(RunFixture.collect().startedAt(NOW).build());
            collectLock.tryAcquire();

            int failed = serviceAt(LATER).failInterruptedRuns();

            assertThat(failed).isZero();
            assertThat(runs.get(running.id()).status()).isEqualTo(RunStatus.RUNNING);
        }

        @Test
        void failInterruptedRuns_evaluationRunning_keepsIt() {
            Run evaluation = runs.insert(
                    RunFixture.evaluation(RunStage.FILTER).startedAt(NOW).build());

            serviceAt(LATER).failInterruptedRuns();

            assertThat(runs.get(evaluation.id()).status()).isEqualTo(RunStatus.RUNNING);
        }

        @Test
        void failInterruptedRuns_done_releasesLock() {
            runs.insert(RunFixture.collect().startedAt(NOW).build());

            serviceAt(LATER).failInterruptedRuns();

            assertThat(collectLock.held()).isFalse();
        }

        @Test
        void failInterruptedRuns_collectionInProgress_keepsItsRuns() {
            QueuedExecutor queued = new QueuedExecutor();
            executor = queued;
            CollectService service = service();
            List<String> runIds = service.start(CollectCommand.ALL);

            service.failInterruptedRuns();

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasStatus(RunStatus.RUNNING);
        }
    }
}
