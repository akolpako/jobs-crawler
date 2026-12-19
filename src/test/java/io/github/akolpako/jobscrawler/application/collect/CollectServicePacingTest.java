package io.github.akolpako.jobscrawler.application.collect;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.SourceRequestsAssert;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.SplittableRandom;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class CollectServicePacingTest extends CollectHarness {

    private static final Instant HALF_PAST_11_PM_13_NOV_LOS_ANGELES = Instant.parse("2026-11-14T07:30:00Z");

    @Nested
    class Pauses {

        @Test
        void start_severalRequests_pausesBeforeEach() {
            jobsch.withPages("java", List.of(card("a1")), List.of(card("a2")))
                    .withText("a1", "Java and Spring.")
                    .withText("a2", "Kotlin and Java.");

            service().start(CollectCommand.ALL);

            assertThat(sleeps)
                    .containsExactly(
                            Duration.ofSeconds(1), Duration.ofSeconds(1), Duration.ofSeconds(1), Duration.ofSeconds(1));
        }

        @Test
        void start_randomJitter_staysWithinHalfOfPause() {
            jobsch.withPages("java", List.of(card("a1")), List.of(card("a2")), List.of(card("a3")));

            random = new SplittableRandom(42);

            service().start(CollectCommand.ALL);

            assertThat(sleeps)
                    .hasSize(6)
                    .allSatisfy(duration ->
                            assertThat(duration).isBetween(Duration.ofMillis(1000), Duration.ofMillis(1500)));
        }
    }

    @Nested
    class DailyBudget {

        private void requestsPerDay(int requestsPerDay) {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withRequestsPerDay(requestsPerDay)
                    .build());
        }

        @Test
        void start_twelveRequests_reservesTwoBatches() {
            oneCardPerPage(12);

            service().start(DRY_RUN);

            assertThat(budget.reservations()).containsExactly("jobsch 2026-11-14 10", "jobsch 2026-11-14 10");
        }

        @Test
        void start_lateEveningUtc_spendsZurichDay() {
            oneCardPerPage(1);

            serviceAt(Instant.parse("2026-11-14T23:30:00Z")).start(DRY_RUN);

            assertThat(budget.reservations()).containsExactly("jobsch 2026-11-15 10");
        }

        @Test
        void start_zoneOfSettingsBehindUtc_spendsDayOfThatZone() {
            settings.replace(SettingsFixture.create()
                    .withTitleRules(RULES)
                    .withZone("America/Los_Angeles")
                    .build());
            oneCardPerPage(1);

            serviceAt(HALF_PAST_11_PM_13_NOV_LOS_ANGELES).start(DRY_RUN);

            assertThat(budget.reservations()).containsExactly("jobsch 2026-11-13 10");
        }

        @Test
        void start_budgetRunsOutWhileSearching_endsOkMarkedBudget() {
            requestsPerDay(2);
            oneCardPerPage(3);

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasMarks(RunMark.BUDGET)
                    .isOk();
        }

        @Test
        void start_budgetRunsOutWhileSearching_stopsRequests() {
            requestsPerDay(2);
            oneCardPerPage(3);

            service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasRequests("search java 0", "search java 1");
        }

        @Test
        void start_budgetRunsOutWhileSearching_keepsStoredCards() {
            requestsPerDay(2);
            oneCardPerPage(3);

            service().start(CollectCommand.ALL);

            assertThat(vacancies.findKnownExternalIds("jobsch", List.of("p0", "p1", "p2")))
                    .containsExactlyInAnyOrder("p0", "p1");
        }

        @Test
        void start_budgetRunsOutOnTexts_endsOkWithCounters() {
            requestsPerDay(3);
            twoEngineersAndAJunior();

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasStatus(RunStatus.OK)
                    .hasMarks(RunMark.BUDGET)
                    .hasCounters(new RunCounters(3, 3, 1, 3, 1, 3, 0, 0, 0, 0, null));
        }

        @Test
        void start_budgetRunsOutOnTexts_leavesRestDiscovered() {
            requestsPerDay(3);
            twoEngineersAndAJunior();

            service().start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.DISCOVERED)).hasSize(1);
        }

        @Test
        void start_budgetRunsOutBetweenRetries_endsMarkedBudget() {
            requestsPerDay(2);
            jobsch.withPages("java", List.of(card("a1"))).failOn("search java 0", unavailable(), unavailable());

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasStatus(RunStatus.OK)
                    .hasMarks(RunMark.BUDGET)
                    .extracting(run -> run.counters().requests())
                    .isEqualTo(2);
        }

        @Test
        void start_budgetRunsOutBetweenRetries_skipsRetryDelay() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withPauseMs(0)
                    .withRequestsPerDay(2)
                    .build());
            jobsch.withPages("java", List.of(card("a1"))).failOn("search java 0", unavailable(), unavailable());

            service().start(CollectCommand.ALL);

            assertThat(sleeps).containsExactly(Duration.ofSeconds(5));
        }

        @Test
        void start_retries_spendBudget() {
            requestsPerDay(3);
            jobsch.withPages("java", List.of(card("a1")), List.of(card("a2")))
                    .failOn("search java 0", unavailable(), unavailable());

            service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasRequests("search java 0", "search java 0", "search java 0");
        }

        @Test
        void start_dryRun_spendsBudget() {
            requestsPerDay(1);
            oneCardPerPage(2);

            List<String> runIds = service().start(DRY_RUN);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks(RunMark.BUDGET);
        }

        @Test
        void start_nextDay_getsNewBudget() {
            requestsPerDay(1);
            oneCardPerPage(2);
            service().start(DRY_RUN);

            List<String> runIds = serviceAt(LATER).start(DRY_RUN);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .extracting(run -> run.counters().requests())
                    .isEqualTo(1);
        }

        @Test
        void start_nextDay_dropsRestOfBatch() {
            CollectService service = service();
            oneCardPerPage(1);
            service.start(DRY_RUN);
            clock.set(LATER);

            service.start(DRY_RUN);

            assertThat(budget.reservations()).containsExactly("jobsch 2026-11-14 10", "jobsch 2026-11-15 10");
        }

        @Test
        void start_limitChanged_dropsRestOfBatch() {
            CollectService service = service();
            oneCardPerPage(1);
            service.start(DRY_RUN);
            requestsPerDay(500);

            service.start(DRY_RUN);

            assertThat(budget.reservations()).containsExactly("jobsch 2026-11-14 10", "jobsch 2026-11-14 10");
        }

        @Test
        void start_afterPreviousRun_countsItsUnspentBatchAsSpent() {
            requestsPerDay(10);
            oneCardPerPage(1);
            service().start(DRY_RUN);

            List<String> runIds = service().start(DRY_RUN);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasStatus(RunStatus.OK)
                    .hasMarks(RunMark.BUDGET, RunMark.SKIPPED)
                    .extracting(run -> run.counters().requests())
                    .isEqualTo(0);
        }

        @Test
        void start_manyRunsInARow_sendNoMoreThanRequestsPerDay() {
            requestsPerDay(25);
            oneCardPerPage(1);
            CollectService service = service();
            IntStream.range(0, 4).forEach(run -> service.start(DRY_RUN));

            service.start(DRY_RUN);

            assertThat(budget.reservations())
                    .containsExactly(
                            "jobsch 2026-11-14 10",
                            "jobsch 2026-11-14 10",
                            "jobsch 2026-11-14 5",
                            "jobsch 2026-11-14 0",
                            "jobsch 2026-11-14 0");
            SourceRequestsAssert.assertThat(jobsch).hasRequests("search java 0", "search java 0", "search java 0");
        }

        @Test
        void start_nextRun_reservesAnewInsteadOfRestOfPrevious() {
            oneCardPerPage(1);
            CollectService service = service();
            service.start(DRY_RUN);

            service.start(DRY_RUN);

            assertThat(budget.reservations()).containsExactly("jobsch 2026-11-14 10", "jobsch 2026-11-14 10");
        }
    }

    @Nested
    class PauseAcrossRuns {

        @BeforeEach
        void onePage() {
            jobsch.withPages("java", List.of(card("a1")));
        }

        @Test
        void start_firstRequest_waitsWholePause() {
            service().start(DRY_RUN);

            assertThat(sleeps).containsExactly(Duration.ofSeconds(1));
        }

        @Test
        void start_longAfterPreviousRun_stillWaitsWholePause() {
            CollectService service = service();
            service.start(DRY_RUN);
            clock.set(NOW.plusSeconds(2));

            service.start(DRY_RUN);

            assertThat(sleeps).containsExactly(Duration.ofSeconds(1), Duration.ofSeconds(1));
        }
    }
}
