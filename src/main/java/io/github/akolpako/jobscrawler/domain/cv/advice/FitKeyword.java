package io.github.akolpako.jobscrawler.domain.cv.advice;

import java.util.List;
import java.util.Objects;

/**
 * A word the vacancy asks for, as the model read it.
 *
 * @param alsoAs       other spellings and synonyms of the term
 * @param vacancyQuote word for word from the vacancy
 */
public record FitKeyword(String term, List<String> alsoAs, KeywordImportance importance, String vacancyQuote) {

    public FitKeyword {
        Objects.requireNonNull(term, "term");
        alsoAs = List.copyOf(alsoAs);
        Objects.requireNonNull(importance, "importance");
        Objects.requireNonNull(vacancyQuote, "vacancyQuote");
    }
}
