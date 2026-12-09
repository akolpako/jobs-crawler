package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.cv.advice.AdvicePriority;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvArea;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvRecommendation;

/** A general recommendation on the headline that quotes the CV of {@link CvExtractFixture} and states no number. */
public final class CvRecommendationFixture {

    public static final String QUOTE = "Senior Java Engineer at Example Systems AG";

    private CvArea area = CvArea.HEADLINE;
    private String cvQuote = QUOTE;
    private String suggestion = "Name your main skill next to your role";

    private CvRecommendationFixture() {}

    public static CvRecommendationFixture create() {
        return new CvRecommendationFixture();
    }

    public CvRecommendationFixture withArea(CvArea area) {
        this.area = area;
        return this;
    }

    public CvRecommendationFixture withCvQuote(String cvQuote) {
        this.cvQuote = cvQuote;
        return this;
    }

    public CvRecommendationFixture withSuggestion(String suggestion) {
        this.suggestion = suggestion;
        return this;
    }

    public CvRecommendation build() {
        return new CvRecommendation(area, AdvicePriority.HIGH, cvQuote, "The headline names no skill", suggestion);
    }
}
