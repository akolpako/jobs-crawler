package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class CollectServiceLimitsResetTest extends CollectHarness {

    private static final Instant HALF_HOUR_LATER = NOW.plus(Duration.ofMinutes(30));
    private static final Instant TWO_HOURS_LATER = NOW.plus(Duration.ofHours(2));
    private static final Instant MINUTE_AFTER_RESET = TWO_HOURS_LATER.plus(Duration.ofMinutes(1));

    private void hourIntervalAndTwoRequestsADay() {
        sourceConfigs.replace(SourceConfigFixture.create()
                .withId("jobsch")
                .withMinIntervalMinutes(60)
                .withRequestsPerDay(2)
                .build());
    }

    private void resetLimitsAt(Instant at) {
        clock.set(at);
        new SourceUsage(runs, budget, resets, new PipelineClock(settings, clock), vacancies).reset("jobsch");
    }

    @Nested
    class BudgetSpentWithinInterval {

        @Test
        void start_afterReset_isNotSkipped() {
            hourIntervalAndTwoRequestsADay();
            oneCardPerPage(3);
            service().start(DRY_RUN);
            resetLimitsAt(HALF_HOUR_LATER);

            List<String> runIds = service().start(DRY_RUN);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasMarks(RunMark.BUDGET)
                    .isOk();
        }

        @Test
        void start_afterReset_spendsTheWholeDailyBudgetAgain() {
            hourIntervalAndTwoRequestsADay();
            oneCardPerPage(3);
            service().start(DRY_RUN);
            resetLimitsAt(HALF_HOUR_LATER);

            List<String> runIds = service().start(DRY_RUN);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .extracting(run -> run.counters().requests())
                    .isEqualTo(2);
        }

        @Test
        void start_secondRunAfterReset_isHeldByTheIntervalAgain() {
            hourIntervalAndTwoRequestsADay();
            oneCardPerPage(1);
            service().start(DRY_RUN);
            resetLimitsAt(HALF_HOUR_LATER);
            serviceAt(HALF_HOUR_LATER.plus(Duration.ofMinutes(1))).start(DRY_RUN);

            List<String> runIds =
                    serviceAt(HALF_HOUR_LATER.plus(Duration.ofMinutes(5))).start(DRY_RUN);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks(RunMark.SKIPPED);
        }
    }

    @Nested
    class CoolingDown {

        private void blockedOnceThenReset() {
            hourIntervalAndTwoRequestsADay();
            jobsch.failOn("search java 0", new SourceBlockedException("jobs.ch search 'java' page 0: HTTP 429"));
            service().start(CollectCommand.ALL);
            resetLimitsAt(TWO_HOURS_LATER);
        }

        @Test
        void start_afterReset_isNotSkipped() {
            blockedOnceThenReset();

            List<String> runIds = serviceAt(MINUTE_AFTER_RESET).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().isOk();
        }

        @Test
        void start_afterReset_sendsRequests() {
            blockedOnceThenReset();

            List<String> runIds = serviceAt(MINUTE_AFTER_RESET).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .extracting(run -> run.counters().requests())
                    .isEqualTo(1);
        }

        @Test
        void start_blockedAgainAfterReset_coolsDownForOneBlockInARow() {
            blockedOnceThenReset();
            jobsch.failOn("search java 0", new SourceBlockedException("jobs.ch search 'java' page 0: HTTP 429"));
            serviceAt(MINUTE_AFTER_RESET).start(CollectCommand.ALL);

            List<String> runIds =
                    serviceAt(TWO_HOURS_LATER.plus(Duration.ofHours(2))).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasMarks(RunMark.SKIPPED)
                    .hasFailedWith("jobsch site blocked the last 1 attempt, the source is cooling down and skipped;"
                            + " the next run is allowed from 2026-11-14T16:00:30Z");
        }
    }
}
