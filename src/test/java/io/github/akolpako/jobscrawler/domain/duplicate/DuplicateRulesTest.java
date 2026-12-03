package io.github.akolpako.jobscrawler.domain.duplicate;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.fixture.PairSignalsFixture;
import io.github.akolpako.jobscrawler.domain.place.PlaceRelation;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class DuplicateRulesTest {

    private static final CandidateStanding OTHER_SITE = CandidateStanding.otherSite(CandidateStanding.Status.OPEN);
    private static final CandidateStanding SAME_SITE_LISTED =
            CandidateStanding.sameSite(true, CandidateStanding.Status.OPEN);
    private static final CandidateStanding SAME_SITE_UNLISTED =
            CandidateStanding.sameSite(false, CandidateStanding.Status.OPEN);

    private final DuplicateRules rules = new DuplicateRules(0.9);

    private PairDecision decide(PairSignalsFixture signals, CandidateStanding standing) {
        return rules.decide(signals.build(), standing);
    }

    @Nested
    class Strong {

        @Test
        void alikeTextOnAnotherSite_merges() {
            PairDecision decision = decide(PairSignalsFixture.create(), OTHER_SITE);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.MERGED, PairRule.STRONG_TEXT);
        }

        @Test
        void sameReferenceWithShortTextAndOtherTitle_merges() {
            PairDecision decision = decide(
                    PairSignalsFixture.create()
                            .withShortText()
                            .withTitle(TitleMatch.DIFFERENT)
                            .withContainment(0.2)
                            .withReference(ReferenceMatch.SAME),
                    OTHER_SITE);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.MERGED, PairRule.STRONG_REFERENCE);
        }

        @ParameterizedTest
        @EnumSource(names = {"CONTAINS", "UNKNOWN"})
        void placeThatAllowsAMerge_merges(PlaceRelation place) {
            PairDecision decision = decide(PairSignalsFixture.create().withPlace(place), OTHER_SITE);

            assertThat(decision.verdict()).isEqualTo(PairVerdict.MERGED);
        }

        @Test
        void compatibleTitle_merges() {
            PairDecision decision = decide(PairSignalsFixture.create().withTitle(TitleMatch.COMPATIBLE), OTHER_SITE);

            assertThat(decision.verdict()).isEqualTo(PairVerdict.MERGED);
        }

        @Test
        void containmentAtTheThreshold_merges() {
            PairDecision decision =
                    decide(PairSignalsFixture.create().withContainment(0.9).withLengthRatio(0.5), OTHER_SITE);

            assertThat(decision.verdict()).isEqualTo(PairVerdict.MERGED);
        }

        @Test
        void closedOnAnotherSite_isReposted() {
            PairDecision decision =
                    decide(PairSignalsFixture.create(), CandidateStanding.otherSite(CandidateStanding.Status.CLOSED));

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.REPOSTED, PairRule.STRONG_TEXT);
        }

        @ParameterizedTest
        @CsvSource({
            "true,  OPEN,     PARALLEL",
            "false, OPEN,     REPOSTED",
            "true,  CLOSED,   REPOSTED",
            "false, REJECTED, MERGED_HIDDEN",
            "true,  REJECTED, PARALLEL"
        })
        void onTheSameSite_timeDecides(boolean seen, CandidateStanding.Status status, PairVerdict expected) {
            PairDecision decision = decide(PairSignalsFixture.create(), CandidateStanding.sameSite(seen, status));

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(expected, PairRule.STRONG_TEXT);
        }
    }

    @Nested
    class Vetoes {

        @Test
        void levelConflictOnAnotherSite_isDoubtful() {
            PairDecision decision =
                    decide(PairSignalsFixture.create().withContainment(1).withLevelConflict(), OTHER_SITE);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TEXT);
        }

        @Test
        void otherReferenceOnAnotherSite_isDoubtful() {
            PairDecision decision =
                    decide(PairSignalsFixture.create().withReference(ReferenceMatch.DIFFERS), OTHER_SITE);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TEXT);
        }

        @Test
        void levelConflictOnTheSameSiteBothListed_isParallel() {
            PairDecision decision = decide(PairSignalsFixture.create().withLevelConflict(), SAME_SITE_LISTED);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.PARALLEL, PairRule.PARALLEL_VETO);
        }

        @Test
        void levelConflictOnTheSameSiteNotListed_isNone() {
            PairDecision decision = decide(PairSignalsFixture.create().withLevelConflict(), SAME_SITE_UNLISTED);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.NONE, PairRule.NONE_VETO);
        }

        @Test
        void sameReferenceAndLevelConflict_doesNotMerge() {
            PairDecision decision = decide(
                    PairSignalsFixture.create()
                            .withContainment(0.3)
                            .withTitle(TitleMatch.DIFFERENT)
                            .withReference(ReferenceMatch.SAME)
                            .withLevelConflict(),
                    OTHER_SITE);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.NONE, PairRule.NONE_VETO);
        }
    }

    @Nested
    class Text {

        @Test
        void shortTextContainedWhole_isNotASignal() {
            PairDecision decision = decide(
                    PairSignalsFixture.create()
                            .withShortText()
                            .withContainment(1)
                            .withTitle(TitleMatch.COMPATIBLE),
                    OTHER_SITE);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.NONE, PairRule.NONE_SHORT_TEXT);
        }

        @Test
        void shortTextWithTheSameTitle_isDoubtfulByTitle() {
            PairDecision decision =
                    decide(PairSignalsFixture.create().withShortText().withContainment(1), OTHER_SITE);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TITLE);
        }

        @Test
        void nestedTextWithLengthsFarApart_isDoubtful() {
            PairDecision decision =
                    decide(PairSignalsFixture.create().withContainment(1).withLengthRatio(0.4), OTHER_SITE);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TEXT);
        }

        @Test
        void containedBelowTheThresholdWithOtherTitle_isDoubtful() {
            PairDecision decision = decide(
                    PairSignalsFixture.create().withContainment(0.6).withTitle(TitleMatch.DIFFERENT), OTHER_SITE);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TEXT);
        }

        @Test
        void containedBelowTheSimilarBoundWithOtherTitle_isNone() {
            PairDecision decision = decide(
                    PairSignalsFixture.create().withContainment(0.59).withTitle(TitleMatch.DIFFERENT), OTHER_SITE);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.NONE, PairRule.NONE_BELOW);
        }

        @Test
        void alikeTextWithOtherTitleOnTheSameSiteListed_isParallel() {
            PairDecision decision =
                    decide(PairSignalsFixture.create().withTitle(TitleMatch.DIFFERENT), SAME_SITE_LISTED);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.PARALLEL, PairRule.SIMILAR_TEXT);
        }

        @Test
        void similarTextBelowTheThresholdOnTheSameSite_isDoubtfulByTitle() {
            PairDecision decision = decide(PairSignalsFixture.create().withContainment(0.7), SAME_SITE_LISTED);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TITLE);
        }

        @Test
        void similarTextWithCompatibleTitleOnTheSameSite_isNone() {
            PairDecision decision = decide(
                    PairSignalsFixture.create().withContainment(0.7).withTitle(TitleMatch.COMPATIBLE),
                    SAME_SITE_LISTED);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.NONE, PairRule.NONE_BELOW);
        }
    }

    @Nested
    class OtherLanguage {

        @Test
        void sameTitleOnAnotherSite_isDoubtful() {
            PairDecision decision = decide(PairSignalsFixture.create().withContainment(0.05), OTHER_SITE);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TITLE);
        }

        @Test
        void sameTitleOnTheSameSite_isDoubtful() {
            PairDecision decision = decide(PairSignalsFixture.create().withContainment(0.05), SAME_SITE_LISTED);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TITLE);
        }

        @Test
        void sameTitleWithOtherReferenceOnTheSameSite_isNone() {
            PairDecision decision = decide(
                    PairSignalsFixture.create().withContainment(0.05).withReference(ReferenceMatch.DIFFERS),
                    SAME_SITE_UNLISTED);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.NONE, PairRule.NONE_BELOW);
        }

        @Test
        void compatibleTitle_isNone() {
            PairDecision decision = decide(
                    PairSignalsFixture.create().withContainment(0.05).withTitle(TitleMatch.COMPATIBLE), OTHER_SITE);

            assertThat(decision.verdict()).isEqualTo(PairVerdict.NONE);
        }
    }

    @Nested
    class Places {

        @ParameterizedTest
        @EnumSource(names = {"SAME_REGION", "UNRESOLVED", "DIFFERENT"})
        void apartOnAnotherSite_isDoubtful(PlaceRelation place) {
            PairDecision decision = decide(PairSignalsFixture.create().withPlace(place), OTHER_SITE);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TEXT);
        }

        @ParameterizedTest
        @EnumSource(names = {"SAME_REGION", "UNRESOLVED", "DIFFERENT"})
        void apartOnTheSameSiteBothListed_isParallel(PlaceRelation place) {
            PairDecision decision = decide(PairSignalsFixture.create().withPlace(place), SAME_SITE_LISTED);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.PARALLEL, PairRule.PARALLEL_PLACE);
        }

        @Test
        void unresolvedOnTheSameSiteNotListed_isDoubtfulByTitle() {
            PairDecision decision =
                    decide(PairSignalsFixture.create().withPlace(PlaceRelation.UNRESOLVED), SAME_SITE_UNLISTED);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TITLE);
        }

        @ParameterizedTest
        @EnumSource(names = {"SAME_REGION", "DIFFERENT"})
        void sameTitleApartOnTheSameSiteNotListed_isNone(PlaceRelation place) {
            PairDecision decision = decide(PairSignalsFixture.create().withPlace(place), SAME_SITE_UNLISTED);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.NONE, PairRule.NONE_PLACE);
        }

        @Test
        void sameTitleUnresolvedWithOtherText_isDoubtful() {
            PairDecision decision = decide(
                    PairSignalsFixture.create().withContainment(0.1).withPlace(PlaceRelation.UNRESOLVED), OTHER_SITE);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TITLE);
        }

        @ParameterizedTest
        @EnumSource(names = {"SAME_REGION", "DIFFERENT"})
        void sameTitleInPlacesApartWithOtherText_isNone(PlaceRelation place) {
            PairDecision decision =
                    decide(PairSignalsFixture.create().withContainment(0.1).withPlace(place), OTHER_SITE);

            assertThat(decision)
                    .extracting(PairDecision::verdict, PairDecision::rule)
                    .containsExactly(PairVerdict.NONE, PairRule.NONE_BELOW);
        }
    }

    @Nested
    class Choice {

        @Test
        void mergeWithZurich_beatsDoubtWithBernOfLargerContainment() {
            DuplicateCandidate bern = new DuplicateCandidate(
                    "vacancy-bern",
                    PairSignalsFixture.create()
                            .withContainment(0.96)
                            .withPlace(PlaceRelation.DIFFERENT)
                            .build(),
                    OTHER_SITE);
            DuplicateCandidate zurich = new DuplicateCandidate(
                    "vacancy-zurich",
                    PairSignalsFixture.create().withContainment(0.95).build(),
                    OTHER_SITE);

            var choice = rules.choose(List.of(bern, zurich));

            assertThat(choice)
                    .get()
                    .extracting(
                            chosen -> chosen.candidate().vacancyId(),
                            chosen -> chosen.decision().verdict())
                    .containsExactly("vacancy-zurich", PairVerdict.MERGED);
        }

        @Test
        void strongPairOnTheSameSite_beatsDoubt() {
            DuplicateCandidate doubtful = new DuplicateCandidate(
                    "vacancy-doubtful",
                    PairSignalsFixture.create()
                            .withContainment(0.97)
                            .withPlace(PlaceRelation.DIFFERENT)
                            .build(),
                    OTHER_SITE);
            DuplicateCandidate reposted = new DuplicateCandidate(
                    "vacancy-reposted",
                    PairSignalsFixture.create().withContainment(0.91).build(),
                    SAME_SITE_UNLISTED);

            var choice = rules.choose(List.of(doubtful, reposted));

            assertThat(choice)
                    .get()
                    .extracting(chosen -> chosen.candidate().vacancyId())
                    .isEqualTo("vacancy-reposted");
        }

        @Test
        void equalVerdicts_sameReferenceGoesFirst() {
            DuplicateCandidate byText = new DuplicateCandidate(
                    "vacancy-text",
                    PairSignalsFixture.create().withContainment(0.99).build(),
                    OTHER_SITE);
            DuplicateCandidate byReference = new DuplicateCandidate(
                    "vacancy-reference",
                    PairSignalsFixture.create()
                            .withContainment(0.92)
                            .withReference(ReferenceMatch.SAME)
                            .build(),
                    OTHER_SITE);

            var choice = rules.choose(List.of(byText, byReference));

            assertThat(choice)
                    .get()
                    .extracting(chosen -> chosen.candidate().vacancyId())
                    .isEqualTo("vacancy-reference");
        }

        @Test
        void equalVerdicts_largerContainmentGoesFirst() {
            DuplicateCandidate lower = new DuplicateCandidate(
                    "vacancy-lower",
                    PairSignalsFixture.create().withContainment(0.7).build(),
                    OTHER_SITE);
            DuplicateCandidate higher = new DuplicateCandidate(
                    "vacancy-higher",
                    PairSignalsFixture.create().withContainment(0.8).build(),
                    OTHER_SITE);

            var choice = rules.choose(List.of(lower, higher));

            assertThat(choice)
                    .get()
                    .extracting(chosen -> chosen.candidate().vacancyId())
                    .isEqualTo("vacancy-higher");
        }

        @Test
        void noCandidate_choosesNothing() {
            var choice = rules.choose(List.of());

            assertThat(choice).isEmpty();
        }
    }
}
