package io.github.akolpako.jobscrawler.application.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.adapter.out.model.MeasuredModel;
import io.github.akolpako.jobscrawler.application.evaluation.RatingOutcome.First;
import io.github.akolpako.jobscrawler.application.evaluation.RatingOutcome.Verdict;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class RatingMeasurementTest {

    private static final String FIXED_TERM = "This is a 6-month contract";

    @TempDir
    Path directory;

    @Nested
    class Report {

        private final ScriptedRatings rejecting = ScriptedRatings.rejecting("employment", FIXED_TERM);

        @Test
        void report_noKeyFile_asksNoModel() {
            assertThat(report(rejecting, "--tier=quality"))
                    .containsExactly("Skipped: no key file was given, so no model was asked.");
            assertThat(rejecting.models).isEmpty();
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "--tier=best",
                    "--repeats=0",
                    "--limit=none",
                    "--key=x",
                    "--set=long",
                    "--provider=gemini",
                    "--provider=openai",
                    "--model=gpt-9"
                })
        void report_unusableArgument_measuresNothing(String argument) throws IOException {
            assertThat(report(rejecting, keyFile(), argument)).containsExactly(RatingMeasurement.USAGE);
        }

        @ParameterizedTest
        @CsvSource({"economy, claude-haiku-5-5", "balanced, claude-sonnet-5-5", "quality, claude-opus-5-5"})
        void report_tier_asksItsLargeModel(String tier, String model) throws IOException {
            List<String> report = report(rejecting, keyFile(), "--tier=" + tier, "--repeats=1", "--limit=100");

            assertThat(report).contains("Model " + model + ", repeats 1, vacancies 10 in 1 batches");
            assertThat(rejecting.models).containsExactly(model);
        }

        @Test
        void report_modelAndTier_measuresNothing() throws IOException {
            assertThat(report(rejecting, keyFile(), "--model=claude-haiku-5-5", "--tier=economy"))
                    .containsExactly(RatingMeasurement.USAGE);
        }

        @Test
        void report_modelNamed_asksIt() throws IOException {
            report(rejecting, keyFile(), "--model=claude-haiku-5-5", "--repeats=1", "--limit=100");

            assertThat(rejecting.models).containsExactly("claude-haiku-5-5");
        }

        @Test
        void report_openAiModel_asksItAndCountsItsPrice() throws IOException {
            ScriptedRatings openAi = rejecting.asOpenAi();

            List<String> report = report(
                    openAi, keyFile(), "--provider=openai", "--model=gpt-6.1-terra", "--repeats=1", "--limit=100");

            assertThat(report)
                    .contains("Model gpt-6.1-terra, repeats 1, vacancies 10 in 1 batches", "Cost: $2.0000, limit $100");
            assertThat(openAi.models).containsExactly("gpt-6.1-terra");
        }

        @Test
        void report_geminiModel_asksItAndCountsItsPrice() throws IOException {
            ScriptedRatings gemini = rejecting.asGemini();

            List<String> report = report(
                    gemini,
                    keyFile(),
                    "--provider=gemini",
                    "--model=gemini-3.5-flash-lite",
                    "--repeats=1",
                    "--limit=100");

            assertThat(report)
                    .contains(
                            "Model gemini-3.5-flash-lite, repeats 1, vacancies 10 in 1 batches",
                            "Cost: $0.3000, limit $100");
            assertThat(gemini.models).containsExactly("gemini-3.5-flash-lite");
        }

        @Test
        void report_noSetNamed_measuresTheShortOne() throws IOException {
            assertThat(report(rejecting, keyFile(), "--repeats=1", "--limit=100"))
                    .contains("Set short", "Model claude-sonnet-5-5, repeats 1, vacancies 10 in 1 batches")
                    .doesNotContain("Reported apart, without a mark");
        }

        @Test
        void report_setPostings_measuresItAndShowsTheOpenCasesApart() throws IOException {
            assertThat(report(rejecting, keyFile(), "--set=postings", "--repeats=1", "--limit=100"))
                    .contains("Set postings", "Model claude-sonnet-5-5, repeats 1, vacancies 18 in 2 batches")
                    .containsSubsequence(
                            "Must be rejected",
                            "Must be rated",
                            "Reported apart, without a mark",
                            "  French without a level: rejected 0 of 1, by the rule language 0, rated 1, no verdict 0",
                            "Pass marks");
        }

        @Test
        void report_setReworded_measuresItInOneBatchPerRepeat() throws IOException {
            assertThat(report(rejecting, keyFile(), "--set=reworded", "--repeats=1", "--limit=100"))
                    .contains("Set reworded", "Model claude-sonnet-5-5, repeats 1, vacancies 8 in 1 batches")
                    .doesNotContain("Reported apart, without a mark");
        }

        @Test
        void report_rejectionWithRuleAndQuote_isStoredWithThem() throws IOException {
            assertThat(report(rejecting, keyFile(), "--repeats=1", "--limit=100"))
                    .containsSequence(
                            "  6-month contract: rejected 1 of 1, by the rule employment 1, rated 0, no verdict 0",
                            "    [REJECTED] employment \"This is a 6-month contract\";"
                                    + " first answer: reject with rule and quote; corrections: 0; onboarding en");
        }

        @Test
        void report_ordinaryVacancy_isStoredWithItsScore() throws IOException {
            assertThat(report(rejecting, keyFile(), "--repeats=1", "--limit=100"))
                    .contains("  permanent contract: rejected 0 of 1, by the rule employment 0, rated 1, no verdict 0")
                    .anyMatch(line ->
                            line.matches("    \\[RATED] \\w+ \\d+; first answer: rate; corrections: 0; onboarding en"));
        }

        @Test
        void report_rejectionCorrected_showsTheFirstAnswerAndTheCorrection() throws IOException {
            assertThat(report(rejecting.withBareAnswers(1), keyFile(), "--repeats=1", "--limit=100"))
                    .contains("    [REJECTED] employment \"This is a 6-month contract\";"
                            + " first answer: reject without rule or quote; corrections: 1; onboarding en");
        }

        @Test
        void report_rejectionNeverCompleted_showsNoVerdictAndTheReasons() throws IOException {
            assertThat(report(rejecting.withBareAnswers(3), keyFile(), "--repeats=1", "--limit=100"))
                    .contains(
                            "  6-month contract: rejected 0 of 1, by the rule employment 0, rated 0, no verdict 1",
                            "    [MISSING] nothing stored; first answer: reject without rule or quote;"
                                    + " corrections: 2; onboarding en",
                            "Calls answered: 3, failed: 0, not made since the limit was spent: 0")
                    .anyMatch(line ->
                            line.startsWith("      refused: Vacancy v4: The verdict is reject, but reject is missing"));
        }

        @Test
        void report_limitSpent_makesNoFurtherCall() throws IOException {
            assertThat(report(rejecting.withBareAnswers(3), keyFile(), "--repeats=1", "--limit=0.01"))
                    .contains(
                            "  a batch of 10: BILLING",
                            "Calls answered: 1, failed: 0, not made since the limit was spent: 1");
        }

        private List<String> report(ScriptedRatings provider, String... arguments) {
            return RatingMeasurement.report(List.of(arguments), (_, purse) -> new MeasuredModel(provider, purse));
        }

        private String keyFile() throws IOException {
            return Files.writeString(directory.resolve("key"), "made-up-key-of-a-test-0000\n")
                    .toString();
        }
    }

    @Nested
    class Marks {

        private final FilterCase breach = RatingCases.all().getFirst();
        private final FilterCase ordinary = RatingCases.all().getLast();
        private final FilterCase open = PostingCases.apart().getFirst();

        @Test
        void all_cases_areHalfBreachesAndHalfOrdinary() {
            assertThat(RatingCases.all())
                    .hasSize(10)
                    .filteredOn(RatingCases::breach)
                    .extracting(FilterCase::rule)
                    .containsExactly("country", "employment", "employment", "language", "level");
        }

        @Test
        void lines_everyVerdictRight_meetAllMarks() {
            assertThat(tally(outcomes(breach, Verdict.REJECTED, 5, "country"), outcomes(ordinary, Verdict.RATED, 5)))
                    .endsWith(
                            "  met  must be rejected, by the right rule: 5 of 5, at least 9 of 10",
                            "  met  must be rejected, the worst case: 5 of 5, at least 4",
                            "  met  must be rated, rejected: 0 of 5, at most 1 in 20",
                            "  met  must be rated, the worst case: 0 of 5 rejected, at most 1",
                            "  met  without a verdict: 0, none allowed");
        }

        @Test
        void lines_rejectionByAnotherRule_isNotCounted() {
            assertThat(tally(
                            outcomes(breach, Verdict.REJECTED, 3, "country"),
                            outcomes(breach, Verdict.REJECTED, 2, "level"),
                            outcomes(ordinary, Verdict.RATED, 5)))
                    .contains(
                            "  MISSED  must be rejected, by the right rule: 3 of 5, at least 9 of 10",
                            "  MISSED  must be rejected, the worst case: 3 of 5, at least 4");
        }

        @Test
        void lines_ordinaryRejectedTwice_missItsMarks() {
            assertThat(tally(
                            outcomes(breach, Verdict.REJECTED, 5, "country"),
                            outcomes(ordinary, Verdict.RATED, 3),
                            outcomes(ordinary, Verdict.REJECTED, 2, "level")))
                    .contains(
                            "  MISSED  must be rated, rejected: 2 of 5, at most 1 in 20",
                            "  MISSED  must be rated, the worst case: 2 of 5 rejected, at most 1");
        }

        @Test
        void lines_verdictMissing_missItsMark() {
            assertThat(tally(
                            outcomes(breach, Verdict.REJECTED, 5, "country"),
                            outcomes(ordinary, Verdict.RATED, 4),
                            outcomes(ordinary, Verdict.MISSING, 1)))
                    .contains("  MISSED  without a verdict: 1, none allowed");
        }

        @Test
        void lines_caseReportedApart_countsForNoMark() {
            assertThat(tally(
                            outcomes(breach, Verdict.REJECTED, 5, "country"),
                            outcomes(ordinary, Verdict.RATED, 5),
                            outcomes(open, Verdict.REJECTED, 3, "language"),
                            outcomes(open, Verdict.MISSING, 1)))
                    .contains(
                            "  French without a level: rejected 3 of 4, by the rule language 3, rated 0, no verdict 1")
                    .endsWith(
                            "  met  must be rejected, by the right rule: 5 of 5, at least 9 of 10",
                            "  met  must be rejected, the worst case: 5 of 5, at least 4",
                            "  met  must be rated, rejected: 0 of 5, at most 1 in 20",
                            "  met  must be rated, the worst case: 0 of 5 rejected, at most 1",
                            "  met  without a verdict: 0, none allowed");
        }

        @Test
        void lines_fewerRepeats_areNotJudged() {
            assertThat(tally(outcomes(breach, Verdict.REJECTED, 1, "country")))
                    .endsWith("  not judged: they are fixed for 5 repeats of every case");
        }

        @SafeVarargs
        private List<String> tally(List<RatingOutcome>... outcomes) {
            return new RatingTally(
                            new RatingSet(List.of(breach, ordinary), List.of(open)),
                            Stream.of(outcomes).flatMap(List::stream).toList())
                    .lines();
        }

        private List<RatingOutcome> outcomes(FilterCase vacancy, Verdict verdict, int times, String... rules) {
            return IntStream.range(0, times)
                    .mapToObj(_ -> new RatingOutcome(
                            vacancy, FilterRules.ONBOARDING_EN, verdict, List.of(rules), "", First.RATE, 0, List.of()))
                    .toList();
        }
    }
}
