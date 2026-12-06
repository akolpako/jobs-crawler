package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.cv.FitKeyword;
import io.github.akolpako.jobscrawler.domain.cv.KeywordImportance;
import java.util.List;

/** A required keyword {@code Kotlin} quoting a vacancy that asks for it. */
public final class FitKeywordFixture {

    public static final String QUOTE = "Experience with Kotlin";

    private String vacancyQuote = QUOTE;

    private FitKeywordFixture() {}

    public static FitKeywordFixture create() {
        return new FitKeywordFixture();
    }

    public FitKeywordFixture withVacancyQuote(String vacancyQuote) {
        this.vacancyQuote = vacancyQuote;
        return this;
    }

    public FitKeyword build() {
        return new FitKeyword("Kotlin", List.of("Kotlin/JVM"), KeywordImportance.REQUIRED, vacancyQuote);
    }
}
