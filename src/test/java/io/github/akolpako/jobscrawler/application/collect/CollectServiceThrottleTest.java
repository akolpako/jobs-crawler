package io.github.akolpako.jobscrawler.application.collect;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.SourceRequestsAssert;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceThrottledException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancyNotFoundException;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunRefusal;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class CollectServiceThrottleTest extends CollectHarness {

    private static final List<String> CHECK_HEADERS = List.of("Content-Type", "Set-Cookie");
    private static final RandomGenerator HALF = new HalfJitter();

    private static SourceThrottledException check(String request) {
        return new SourceThrottledException(request + ": HTTP 429", CHECK_HEADERS);
    }

    private static SourceThrottledException[] checks(String request, int inARow) {
        return Stream.generate(() -> check(request)).limit(inARow).toArray(SourceThrottledException[]::new);
    }

    private void oneVacancyWithText() {
        jobsch.withPages("java", List.of(card("a1"))).withText("a1", "Java and Spring.");
    }

    @Nested
    class Repeats {

        @Test
        void start_checkThenRepeatPasses_endsOkWithoutMarks() {
            oneVacancyWithText();
            jobsch.failOn("search java 0", check("search java 0"));

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().isOk().hasMarks();
        }

        @Test
        void start_checkThenRepeatPasses_waitsFifteenSecondsInsteadOfPause() {
            oneVacancyWithText();
            jobsch.failOn("search java 0", check("search java 0"));

            service().start(CollectCommand.ALL);

            assertThat(sleeps).containsExactly(Duration.ofSeconds(1), Duration.ofSeconds(15), Duration.ofSeconds(1));
        }

        @Test
        void start_fiveChecksThenRepeatPasses_waitsTwoMinutesBeforeEachLaterRepeat() {
            oneVacancyWithText();
            jobsch.failOn("text a1", checks("text a1", 5));

            List<String> runIds = service().start(CollectCommand.ALL);

            assertThat(sleeps)
                    .containsExactly(
                            Duration.ofSeconds(1),
                            Duration.ofSeconds(1),
                            Duration.ofSeconds(15),
                            Duration.ofSeconds(120),
                            Duration.ofSeconds(120),
                            Duration.ofSeconds(120),
                            Duration.ofSeconds(120));
            RunsAssert.assertThat(runsOf(runIds)).singleElement().isOk().hasMarks();
        }

        @Test
        void start_fiveChecksOnEachOfTwoRequests_givesEachItsOwnAttempts() {
            oneVacancyWithText();
            jobsch.failOn("search java 0", checks("search java 0", 5)).failOn("text a1", checks("text a1", 5));

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().isOk().hasMarks();
            assertThat(vacancies.findByStatus(VacancyStatus.DISCOVERED)).isEmpty();
        }

        @Test
        void start_randomJitter_staysWithinHalfOfTheWait() {
            oneVacancyWithText();
            jobsch.failOn("text a1", check("text a1"), check("text a1"));
            random = HALF;

            service().start(CollectCommand.ALL);

            assertThat(sleeps).contains(Duration.ofMillis(18_750), Duration.ofSeconds(150));
        }

        @Test
        void start_fiveChecksOnDifferentRequests_collectsEverything() {
            jobsch.withPages("java", List.of(card("a1"), card("a2")), List.of(card("a3"), card("a4")))
                    .withText("a1", "Java and Spring.")
                    .withText("a2", "Kotlin and Java.")
                    .withText("a3", "Java and Quarkus.")
                    .withText("a4", "Java and Micronaut.")
                    .failOn("search java 0", check("search java 0"))
                    .failOn("search java 1", check("search java 1"))
                    .failOn("text a1", check("text a1"))
                    .failOn("text a2", check("text a2"), check("text a2"))
                    .failOn("text a3", check("text a3"));

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().isOk().hasMarks();
            assertThat(vacancies.findByStatus(VacancyStatus.DISCOVERED)).isEmpty();
        }

        @Test
        void start_repeats_spendBudget() {
            oneVacancyWithText();
            jobsch.failOn("search java 0", check("search java 0"), check("search java 0"));

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .extracting(run -> run.counters().requests())
                    .isEqualTo(4);
        }

        @Test
        void start_budgetRunsOutWhileWaiting_endsOkMarkedBudget() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withRequestsPerDay(1)
                    .build());
            oneVacancyWithText();
            jobsch.failOn("search java 0", check("search java 0"));

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().isOk().hasMarks(RunMark.BUDGET);
        }

        @Test
        void start_budgetRunsOutBetweenRepeats_stopsAtTheLastAllowedAttempt() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withRequestsPerDay(4)
                    .build());
            oneVacancyWithText();
            jobsch.failOn("text a1", checks("text a1", 5));

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().isOk().hasMarks(RunMark.BUDGET);
            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts("a1", "a1", "a1");
        }

        @Test
        void start_interruptedWhileWaiting_failsRun() {
            oneVacancyWithText();
            jobsch.failOn("search java 0", check("search java 0"));
            sleeper = CollectServiceThrottleTest::interruptedOnRepeat;

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasStatus(RunStatus.FAILED);
        }
    }

    @Nested
    class SixChecksInARow {

        private void sixChecksOnFirstText() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withMinIntervalMinutes(60)
                    .build());
            oneVacancyWithText();
            jobsch.failOn("text a1", checks("text a1", 6));
        }

        @Test
        void start_sixChecksInARow_endsOkMarkedThrottledWithRefusal() {
            sixChecksOnFirstText();
            sleeper = clock::advance;

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasStatus(RunStatus.OK)
                    .hasMarks(RunMark.THROTTLED)
                    .hasRefusal(new RunRefusal(7, 497, CHECK_HEADERS, null))
                    .hasErrors("text a1: HTTP 429");
        }

        @Test
        void start_sixChecksInARow_stopsTheSource() {
            sixChecksOnFirstText();

            service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts("a1", "a1", "a1", "a1", "a1", "a1");
        }

        @Test
        void start_afterThrottledRun_collectsOnceIntervalPassed() {
            sixChecksOnFirstText();
            service().start(CollectCommand.ALL);

            List<String> runIds = serviceAt(NOW.plus(Duration.ofMinutes(61))).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().isOk().hasMarks();
        }

        @Test
        void start_blockedAfterThrottledAfterBlocked_coolsDownAsAFirstBlock() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withMinIntervalMinutes(60)
                    .build());
            oneVacancyWithText();
            jobsch.failOn("search java 0", new SourceBlockedException("jobs.ch search 'java' page 0: HTTP 429"));
            service().start(CollectCommand.ALL);
            jobsch.failOn("text a1", checks("text a1", 6));
            serviceAt(NOW.plus(Duration.ofHours(6))).start(CollectCommand.ALL);
            jobsch.failOn("search java 0", new SourceBlockedException("jobs.ch search 'java' page 0: HTTP 429"));
            Instant third = NOW.plus(Duration.ofHours(7));
            serviceAt(third).start(CollectCommand.ALL);

            List<String> runIds = serviceAt(third.plus(Duration.ofHours(7))).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().isOk();
        }
    }

    @Nested
    class NotFoundWithoutPage {

        private void fourPostings() {
            jobsch.withPages("java", List.of(card("a1"), card("a2"), card("a3"), card("a4")))
                    .withText("a4", "Java and Spring.");
        }

        private static VacancyNotFoundException bare(String externalId) {
            return new VacancyNotFoundException("text " + externalId + ": HTTP 404 without a page", true);
        }

        @Test
        void start_bareNotFound_closesTheVacancy() {
            fourPostings();
            jobsch.failOn("text a1", bare("a1"));

            service().start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.CLOSED)).hasSize(3);
        }

        @Test
        void start_threeBareNotFoundInARow_stopsTextsAndKeepsTheThird() {
            fourPostings();
            jobsch.failOn("text a1", bare("a1")).failOn("text a2", bare("a2")).failOn("text a3", bare("a3"));

            List<String> runIds = service().start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.CLOSED)).hasSize(2);
            assertThat(vacancies.findByStatus(VacancyStatus.DISCOVERED)).hasSize(2);
            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasStatus(RunStatus.OK)
                    .hasMarks()
                    .hasErrors("three postings in a row answered 404");
        }

        @Test
        void start_otherAnswerBetween_breaksTheRow() {
            jobsch.withPages("java", List.of(card("a1"), card("a2"), card("a3"), card("a4")))
                    .withText("a2", "Java and Spring.")
                    .failOn("text a1", bare("a1"))
                    .failOn("text a3", bare("a3"))
                    .failOn("text a4", bare("a4"));

            List<String> runIds = service().start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.CLOSED)).hasSize(3);
            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasErrors();
        }
    }

    private static void interruptedOnRepeat(Duration duration) throws InterruptedException {
        if (duration.equals(Duration.ofSeconds(15))) {
            throw new InterruptedException("server stopping");
        }
    }

    private static final class HalfJitter implements RandomGenerator {

        @Override
        public long nextLong() {
            return 0L;
        }

        @Override
        public double nextDouble() {
            return 0.5;
        }
    }
}
