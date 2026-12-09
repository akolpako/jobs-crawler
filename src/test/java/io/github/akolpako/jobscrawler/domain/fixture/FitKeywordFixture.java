package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.cv.advice.FitKeyword;
import io.github.akolpako.jobscrawler.domain.cv.advice.KeywordImportance;
import java.util.List;

/** A required keyword {@code Kotlin} quoting a vacancy that asks for it. */
public final class FitKeywordFixture {

    public static final String QUOTE = "Experience with Kotlin";

    private String term = "Kotlin";
    private List<String> alsoAs = List.of("Kotlin/JVM");
    private KeywordImportance importance = KeywordImportance.REQUIRED;
    private String vacancyQuote = QUOTE;

    private FitKeywordFixture() {}

    public static FitKeywordFixture create() {
        return new FitKeywordFixture();
    }

    public FitKeywordFixture withTerm(String term, String... alsoAs) {
        this.term = term;
        this.alsoAs = List.of(alsoAs);
        return this;
    }

    public FitKeywordFixture preferred() {
        this.importance = KeywordImportance.PREFERRED;
        return this;
    }

    public FitKeywordFixture withVacancyQuote(String vacancyQuote) {
        this.vacancyQuote = vacancyQuote;
        return this;
    }

    public FitKeyword build() {
        return new FitKeyword(term, alsoAs, importance, vacancyQuote);
    }
}
