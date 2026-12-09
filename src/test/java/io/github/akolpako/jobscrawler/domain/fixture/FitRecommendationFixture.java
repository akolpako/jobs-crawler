package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.cv.advice.AdvicePriority;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitKind;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitRecommendation;

/**
 * A recommendation to bring forward the line of the CV of {@link CvExtractFixture} for the requirement of
 * {@link FitKeywordFixture}; it states no number.
 */
public final class FitRecommendationFixture {

    private FitKind kind = FitKind.EMPHASIZE;
    private String vacancyQuote = FitKeywordFixture.QUOTE;
    private String cvQuote = CvRecommendationFixture.QUOTE;
    private String suggestion = "Put the JVM languages you used first";

    private FitRecommendationFixture() {}

    public static FitRecommendationFixture create() {
        return new FitRecommendationFixture();
    }

    /** Asks about experience the CV does not show: no line of the CV. */
    public FitRecommendationFixture addIfTrue() {
        this.kind = FitKind.ADD_IF_TRUE;
        this.cvQuote = "";
        return this;
    }

    public FitRecommendationFixture withKind(FitKind kind) {
        this.kind = kind;
        return this;
    }

    public FitRecommendationFixture withVacancyQuote(String vacancyQuote) {
        this.vacancyQuote = vacancyQuote;
        return this;
    }

    public FitRecommendationFixture withCvQuote(String cvQuote) {
        this.cvQuote = cvQuote;
        return this;
    }

    public FitRecommendationFixture withSuggestion(String suggestion) {
        this.suggestion = suggestion;
        return this;
    }

    public FitRecommendation build() {
        return new FitRecommendation(kind, AdvicePriority.MEDIUM, vacancyQuote, cvQuote, suggestion);
    }
}
