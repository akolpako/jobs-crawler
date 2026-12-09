package io.github.akolpako.jobscrawler.domain.cv.advice;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.fixture.CvRecommendationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FitKeywordFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FitRecommendationFixture;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class AdviceChecksTest {

    private static final String CV = "Alex Example\nSenior Java Engineer at Example Systems AG\n"
            + "Cut the release time by 30 % for 1,200 merchants in 2021.";
    private static final String VACANCY = "Kotlin Engineer\nExperience with Kotlin. A team of 150 people.";

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "Say you cut it by 40%|40",
                "A budget of CHF 500|500",
                "Serving 5k users|5",
                "Raised EUR 2M|2",
                "Name the 4500 users|4500",
            })
    void claimedNumbers_metricLike_areClaims(String suggestion, String claim) {
        assertThat(AdviceChecks.claimedNumbers(suggestion)).containsExactly(claim);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "Shorten it to 2 pages",
                "Keep 3-4 points per job",
                "Since 2019 you lead the team",
                "Put the 5 key skills first",
            })
    void claimedNumbers_smallCountsAndYears_areNone(String suggestion) {
        assertThat(AdviceChecks.claimedNumbers(suggestion)).isEmpty();
    }

    @Test
    void ofReview_numbersAndQuoteOfTheCv_passes() {
        CvRecommendation backed = CvRecommendationFixture.create()
                .withSuggestion("Put the 30% and the 1200 merchants first")
                .build();

        assertThat(AdviceChecks.ofReview(List.of(backed), CV)).isEmpty();
    }

    @Test
    void ofReview_quoteWrittenLoosely_passes() {
        CvRecommendation loose = CvRecommendationFixture.create()
                .withCvQuote("senior java engineer  at Example Systems AG")
                .build();

        assertThat(AdviceChecks.ofReview(List.of(loose), CV)).isEmpty();
    }

    @Test
    void ofReview_emptyQuote_isAboutTheWholeCv() {
        CvRecommendation whole =
                CvRecommendationFixture.create().withCvQuote("").build();

        assertThat(AdviceChecks.ofReview(List.of(whole), CV)).isEmpty();
    }

    @Test
    void ofReview_thirteenRecommendations_refusesTheThirteenth() {
        List<CvRecommendation> many = java.util.Collections.nCopies(
                13, CvRecommendationFixture.create().build());

        assertThat(AdviceChecks.ofReview(many, CV))
                .containsExactly(new AdviceChecks.Problem(12, "recommendation 13", "more than 12 recommendations"));
    }

    @Test
    void ofFit_numberOfTheVacancy_passes() {
        FitRecommendation backed = FitRecommendationFixture.create()
                .withSuggestion("Say you worked in a team close to 150 people")
                .build();

        assertThat(AdviceChecks.ofFit(List.of(), List.of(backed), CV, VACANCY)).isEmpty();
    }

    @Test
    void ofFit_addIfTrueWithCvQuote_isRefused() {
        FitRecommendation claimed =
                FitRecommendationFixture.create().withKind(FitKind.ADD_IF_TRUE).build();

        assertThat(AdviceChecks.ofFit(List.of(), List.of(claimed), CV, VACANCY))
                .extracting(AdviceChecks.Problem::correction)
                .containsExactly("recommendation 1: add_if_true quotes no line of the CV: the CV does not show it");
    }

    @Test
    void ofFit_emphasizeWithoutCvQuote_isRefused() {
        FitRecommendation unquoted =
                FitRecommendationFixture.create().withCvQuote("").build();

        assertThat(AdviceChecks.ofFit(List.of(), List.of(unquoted), CV, VACANCY))
                .extracting(AdviceChecks.Problem::correction)
                .containsExactly("recommendation 1: the CV quote is missing; only add_if_true goes without one");
    }

    @Test
    void ofFit_addIfTrueWithoutCvQuote_passes() {
        FitRecommendation asked = FitRecommendationFixture.create().addIfTrue().build();

        assertThat(AdviceChecks.ofFit(List.of(), List.of(asked), CV, VACANCY)).isEmpty();
    }

    @Test
    void ofFit_keywordQuoteNotInVacancy_isRefusedAndDropLineNamesIt() {
        FitKeyword invented = FitKeywordFixture.create()
                .withVacancyQuote("Ten years of Scala")
                .build();

        assertThat(AdviceChecks.ofFit(List.of(invented), List.of(), CV, VACANCY))
                .extracting(AdviceChecks.Problem::dropped)
                .containsExactly("keyword 1 dropped: the vacancy quote is not in the vacancy");
    }
}
