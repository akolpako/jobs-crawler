package io.github.akolpako.jobscrawler.application.collect;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.ForwardingRunRepository;
import io.github.akolpako.jobscrawler.application.fake.SourceRequestsAssert;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.out.collect.SiteAnswer;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceThrottledException;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.shared.Sleeper;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.fixture.NextAttemptFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceRequestFixture;
import io.github.akolpako.jobscrawler.domain.run.RequestOutcome;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.WaitReason;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class CollectServiceRequestsTest extends CollectHarness {

    private static final SiteAnswer CHECK = SiteAnswer.of(429, null);

    private final List<Run> storedDuringWaits = new ArrayList<>();

    @BeforeEach
    void watchTheStoredRunWhileItWaits() {
        sleeper = duration -> {
            storedDuringWaits.addAll(runs.findByStatus(RunStatus.RUNNING));
            recordSlice(duration);
            clock.advance(duration);
        };
    }

    private static SourceThrottledException check() {
        return new SourceThrottledException("jobs.ch: HTTP 429", List.of());
    }

    private static SourceRequestFixture request(int n, Instant sentAt) {
        return SourceRequestFixture.create()
                .withN(n)
                .sentAt(sentAt, 0)
                .withHeaders(null, null, null)
                .withSetCookieNames();
    }

    private static NextAttemptFixture next(WaitReason reason, int attempt, Instant at, Duration pause) {
        return NextAttemptFixture.create()
                .withReason(reason)
                .withPause(pause)
                .withAttempt(attempt)
                .at(at);
    }

    private void oneVacancyWithText() {
        jobsch.withPages("java", List.of(card("a1"))).withText("a1", "Java and Spring.");
    }

    @Nested
    class Recording {

        @Test
        void start_searchThenText_recordsEachOnce() {
            oneVacancyWithText();

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .isOk()
                    .hasJournal(
                            request(1, NOW.plusSeconds(1))
                                    .ofSearch("java", null, 1)
                                    .withFound(1)
                                    .build(),
                            request(2, NOW.plusSeconds(2))
                                    .ofPosting("a1")
                                    .answered(200, RequestOutcome.OK)
                                    .build());
        }

        @Test
        void start_repeatsAfterFailureAndCheck_recordsEveryAttempt() {
            oneVacancyWithText();
            jobsch.failOn("text a1", unavailable(), check()).withAnswers("text a1", SiteAnswer.of(503, null), CHECK);

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .isOk()
                    .hasJournal(
                            request(1, NOW.plusSeconds(1))
                                    .ofSearch("java", null, 1)
                                    .withFound(1)
                                    .build(),
                            request(2, NOW.plusSeconds(2))
                                    .ofPosting("a1")
                                    .answered(503, RequestOutcome.UNAVAILABLE)
                                    .build(),
                            request(3, NOW.plusSeconds(8))
                                    .ofPosting("a1")
                                    .withAttempt(2)
                                    .answered(429, RequestOutcome.THROTTLED)
                                    .build(),
                            request(4, NOW.plusSeconds(23))
                                    .ofPosting("a1")
                                    .withAttempt(3)
                                    .answered(200, RequestOutcome.OK)
                                    .build());
        }

        @Test
        void start_blocked_recordsTheRefusalLast() {
            jobsch.failOn("search java 0", new SourceBlockedException("jobs.ch: 429"))
                    .withAnswers("search java 0", SiteAnswer.of(429, "3600"));

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasRefusalStatus(429)
                    .hasJournal(request(1, NOW.plusSeconds(1))
                            .ofSearch("java", null, 1)
                            .answered(429, RequestOutcome.BLOCKED)
                            .withHeaders(null, null, "3600")
                            .build());
        }

        @Test
        void start_postingTakenDown_recordsItGone() {
            jobsch.withPages("java", List.of(card("a1")));

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .extracting(run -> run.requests().getLast().outcome())
                    .isEqualTo(RequestOutcome.GONE);
        }

        @Test
        void start_crashOnARequest_recordsItAsError() {
            jobsch.failOn("search java 0", new IllegalStateException("bug"));

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasStatus(RunStatus.FAILED)
                    .hasJournal(request(1, NOW.plusSeconds(1))
                            .ofSearch("java", null, 1)
                            .answered(null, RequestOutcome.ERROR)
                            .build());
        }
    }

    @Nested
    class Waiting {

        @Test
        void start_firstRequest_storesThePauseBeforeIt() {
            service().start(CollectCommand.ALL);

            RunsAssert.assertThat(storedDuringWaits)
                    .singleElement()
                    .hasJournal()
                    .isWaitingFor(next(WaitReason.PAUSE, 1, NOW.plusSeconds(1), Duration.ofSeconds(1))
                            .ofSearch("java", null, 1)
                            .build());
        }

        @Test
        void start_unavailable_storesTheRetryAndItsReason() {
            oneVacancyWithText();
            jobsch.failOn("text a1", unavailable());

            service().start(CollectCommand.ALL);

            RunsAssert.assertThat(storedDuringWaits)
                    .last()
                    .isWaitingFor(next(WaitReason.UNAVAILABLE, 2, NOW.plusSeconds(8), Duration.ofSeconds(6))
                            .ofPosting("a1")
                            .build());
        }

        @Test
        void start_secondCheck_storesBothRefusalsDuringTheTwoMinutes() {
            oneVacancyWithText();
            jobsch.failOn("search java 0", check(), check()).withAnswers("search java 0", CHECK, CHECK);

            service().start(DRY_RUN);

            assertThat(sleeps).last().isEqualTo(Duration.ofSeconds(120));
            RunsAssert.assertThat(storedDuringWaits)
                    .last()
                    .hasCounters(new RunCounters(0, 0, 0, 0, 0, 2, 0, 0, 0, 0, null))
                    .hasJournal(
                            request(1, NOW.plusSeconds(1))
                                    .ofSearch("java", null, 1)
                                    .answered(429, RequestOutcome.THROTTLED)
                                    .build(),
                            request(2, NOW.plusSeconds(16))
                                    .ofSearch("java", null, 1)
                                    .withAttempt(2)
                                    .answered(429, RequestOutcome.THROTTLED)
                                    .build())
                    .isWaitingFor(next(WaitReason.THROTTLED, 3, NOW.plusSeconds(136), Duration.ofSeconds(120))
                            .ofSearch("java", null, 1)
                            .build());
        }

        @Test
        void start_slowWrites_leaveThePauseBetweenRequestsAsItIs() {
            jobsch.withPages("java", List.of(card("a1")), List.of(card("a2")));
            journal = new SlowRuns(runs);

            List<String> runIds = service().start(DRY_RUN);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .extracting(run -> Duration.between(
                            run.requests().getFirst().sentAt(),
                            run.requests().getLast().sentAt()))
                    .isEqualTo(Duration.ofSeconds(1));
        }
    }

    @Nested
    class Lost {

        @Test
        void start_runClosedByAnotherInstanceDuringARequest_sendsNothingMore() {
            oneVacancyWithText();
            sleeper = closingTheRun();

            List<String> runIds = service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasRequests("search java 0");
            RunAssert.assertThat(runs.get(runIds.getFirst())).hasFailedWith(CollectService.INTERRUPTED);
        }

        private Sleeper closingTheRun() {
            return duration -> runs.findByStatus(RunStatus.RUNNING).forEach(this::close);
        }

        private void close(Run running) {
            running.fail(CollectService.INTERRUPTED, NOW);
            runs.update(running);
        }
    }

    private final class SlowRuns extends ForwardingRunRepository {

        SlowRuns(RunRepository delegate) {
            super(delegate);
        }

        @Override
        public Run update(Run run) {
            clock.advance(Duration.ofMillis(200));
            return super.update(run);
        }
    }
}
