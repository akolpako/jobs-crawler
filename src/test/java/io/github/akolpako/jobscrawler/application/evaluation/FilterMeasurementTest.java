package io.github.akolpako.jobscrawler.application.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.adapter.out.model.MeasuredModel;
import io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Group;
import io.github.akolpako.jobscrawler.application.evaluation.FilterOutcome.Verdict;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FilterMeasurementTest {

    private static final String FREELANCE = "on a freelance basis";
    private static final String PERMANENT = "A permanent contract, 100%";

    @TempDir
    Path directory;

    @Nested
    class Report {

        @Test
        void report_noKeyFile_isSkipped() {
            assertThat(report(new ScriptedProvider("yes"), "--repeats=1"))
                    .containsExactly("Skipped: no key file was given, so no model was asked.");
        }

        @Test
        void report_missingKeyFile_saysNothingOfItsPath() {
            assertThat(report(
                            new ScriptedProvider("yes"),
                            directory.resolve("absent").toString()))
                    .containsExactly("Nothing was measured: the key file cannot be read or holds no key.");
        }

        @Test
        void report_unknownArgument_measuresNothing() throws IOException {
            assertThat(report(new ScriptedProvider("yes"), keyFile(), "--repeat=1"))
                    .containsExactly(FilterMeasurement.USAGE);
        }

        @Test
        void report_confirmedRejection_isCountedByItsRule() throws IOException {
            assertThat(report(new ScriptedProvider("yes", FREELANCE), keyFile(), "--repeats=1", "--limit=100"))
                    .contains(
                            "  freelance: rejected 1 of 1 (employment 1), dropped by the check 0, refused by the server 0, no verdict 0",
                            "  permanent contract: rejected 0 of 1, dropped by the check 0, refused by the server 0, no verdict 0",
                            "Batches with a missing verdict: 0");
        }

        @Test
        void report_rejectionTheCheckRefutes_isShownAsDroppedWithItsWords() throws IOException {
            assertThat(report(new ScriptedProvider("no", PERMANENT), keyFile(), "--repeats=1", "--limit=100"))
                    .contains(
                            "  permanent contract: rejected 0 of 1, dropped by the check 1, refused by the server 0, no verdict 0",
                            "    check: Employment, quote \"A permanent contract, 100%\", states \"what the text states\","
                                    + " fail case \"temporary work, freelance, a fixed-term contract\", breaks no");
        }

        @Test
        void report_quoteNotInTheVacancy_isShownAsRefusedByTheServer() throws IOException {
            assertThat(report(
                            new ScriptedProvider("yes", FREELANCE).misquoting(),
                            keyFile(),
                            "--repeats=1",
                            "--limit=100"))
                    .contains(
                            "  freelance: rejected 0 of 1, dropped by the check 0, refused by the server 1, no verdict 0",
                            "    filter: rejected it",
                            "    refused by the server: employment, quote \"on a freelance basis in other words\","
                                    + " found \"not permanent\"");
        }

        @Test
        void report_checkWithoutAnswer_isShownAsDroppedWithTheWordsOfTheFilter() throws IOException {
            assertThat(report(
                            new ScriptedProvider("yes", PERMANENT).withSilentCheck(),
                            keyFile(),
                            "--repeats=1",
                            "--limit=100"))
                    .contains(
                            "  permanent contract: rejected 0 of 1, dropped by the check 1, refused by the server 0,"
                                    + " no verdict 0",
                            "    filter: employment, quote \"A permanent contract, 100%\", found \"not permanent\"",
                            "    check: no usable answer");
        }

        @Test
        void report_vacancyTheFilterPasses_isShownAsPassedByIt() throws IOException {
            assertThat(report(new ScriptedProvider("yes"), keyFile(), "--repeats=1", "--limit=100"))
                    .containsSequence("  [PASSED] freelance, onboarding en", "    filter: passed it");
        }

        @Test
        void report_providerDown_showsEveryVacancyWithoutVerdict() throws IOException {
            assertThat(report(ScriptedProvider.down(), keyFile(), "--repeats=1"))
                    .contains(
                            "  freelance: rejected 0 of 1, dropped by the check 0, refused by the server 0, no verdict 1",
                            "Batches with a missing verdict: 3",
                            "  a batch of 10: UNAVAILABLE",
                            "Calls answered: 0, failed: 3, not made since the limit was spent: 0");
        }

        @Test
        void report_limitSpent_makesNoFurtherCall() throws IOException {
            ScriptedProvider provider = new ScriptedProvider("yes");

            List<String> report = report(provider, keyFile(), "--repeats=20", "--limit=0.01");

            assertThat(provider.messages).hasSizeLessThanOrEqualTo(4);
            assertThat(report).contains("  a batch of 10: BILLING");
        }

        @Test
        void report_anyBatch_asksForNoPlace() throws IOException {
            ScriptedProvider provider = new ScriptedProvider("yes");

            report(provider, keyFile(), "--repeats=5", "--limit=100");

            assertThat(provider.messages)
                    .isNotEmpty()
                    .allSatisfy(message -> assertThat(message).contains("\"places\":[]"));
        }

        private List<String> report(ScriptedProvider provider, String... arguments) {
            return FilterMeasurement.report(List.of(arguments), (_, purse) -> new MeasuredModel(provider, purse));
        }

        private String keyFile() throws IOException {
            return Files.writeString(directory.resolve("key"), "made-up-key-of-a-test-0000\n")
                    .toString();
        }
    }

    @Nested
    class Deck {

        private final List<FilterDeck.Hand> hands = FilterDeck.hands(FilterCases.all(), 20);

        @Test
        void hands_twentyRepeats_haveEveryCaseTwentyTimes() {
            assertThat(hands.stream().flatMap(hand -> hand.cases().stream()))
                    .hasSize(480)
                    .allSatisfy(vacancy -> assertThat(hands.stream()
                                    .flatMap(hand -> hand.cases().stream())
                                    .filter(vacancy::equals))
                            .hasSize(20));
        }

        @Test
        void hands_anyBatch_hasNoCaseTwice() {
            assertThat(hands)
                    .hasSize(50)
                    .allSatisfy(hand ->
                            assertThat(hand.cases()).doesNotHaveDuplicates().hasSizeLessThanOrEqualTo(10));
        }

        @Test
        void all_groups_haveTheSizesOfThePlan() {
            assertThat(FilterCases.all())
                    .extracting(FilterCase::group)
                    .containsOnly(Group.values())
                    .filteredOn(Group.MUST_PASS::equals)
                    .hasSize(12);
            assertThat(FilterCases.all())
                    .filteredOn(vacancy -> vacancy.group() == Group.MUST_REJECT)
                    .hasSize(8);
        }
    }

    @Nested
    class Marks {

        private final FilterCase good = FilterCases.all().getFirst();
        private final FilterCase bad = FilterCases.all().stream()
                .filter(vacancy -> vacancy.group() == Group.MUST_REJECT)
                .findFirst()
                .orElseThrow();

        @Test
        void lines_twoWrongOfTwenty_meetTheMarksOfMustPass() {
            assertThat(tally(good, outcomes(good, Verdict.PASSED, 18), outcomes(good, Verdict.REJECTED, 2)))
                    .contains(
                            "  met  must pass, wrongly rejected: 2 of 20, at most 4",
                            "  met  must pass, the worst case: 2 of 20, at most 2");
        }

        @Test
        void lines_threeWrongOfTwenty_missTheMarkOfOneCase() {
            assertThat(tally(good, outcomes(good, Verdict.PASSED, 17), outcomes(good, Verdict.REJECTED, 3)))
                    .contains("  MISSED  must pass, the worst case: 3 of 20, at most 2");
        }

        @Test
        void lines_missingVerdicts_countAgainstTheMarks() {
            assertThat(tally(good, outcomes(good, Verdict.PASSED, 17), outcomes(good, Verdict.MISSING, 3)))
                    .contains(
                            "  MISSED  must pass, the worst case: 3 of 20, at most 2",
                            "  counted against the marks for want of a verdict: 3");
        }

        @Test
        void lines_sixteenOfTwentyRejected_missTheMarkOfOneCase() {
            assertThat(tally(bad, outcomes(bad, Verdict.REJECTED, 16), outcomes(bad, Verdict.PASSED, 4)))
                    .contains("  MISSED  must be rejected, the worst case: 16 of 20, at least 17");
        }

        @Test
        void lines_fewerRepeats_areNotJudged() {
            assertThat(tally(good, outcomes(good, Verdict.PASSED, 1)))
                    .contains("  not judged: they are fixed for 20 repeats of every case");
        }

        @SafeVarargs
        private List<String> tally(FilterCase vacancy, List<FilterOutcome>... outcomes) {
            return new FilterTally(
                            List.of(vacancy),
                            Stream.of(outcomes).flatMap(List::stream).toList())
                    .lines();
        }

        private List<FilterOutcome> outcomes(FilterCase vacancy, Verdict verdict, int times) {
            return IntStream.range(0, times)
                    .mapToObj(_ -> new FilterOutcome(
                            vacancy, FilterRules.ONBOARDING_EN, verdict, List.of(), List.of(), List.of(), List.of()))
                    .toList();
        }
    }
}
