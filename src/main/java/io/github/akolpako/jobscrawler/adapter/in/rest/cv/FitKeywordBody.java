package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.cv.FitKeyword;
import io.github.akolpako.jobscrawler.domain.cv.KeywordImportance;
import java.util.List;

/** A word the vacancy asks for, as the model read it; {@code vacancyQuote} is word for word from the vacancy. */
record FitKeywordBody(
        String term,
        List<String> alsoAs,
        @KeysOf(KeywordImportance.class) String importance,
        String vacancyQuote) {

    static FitKeywordBody from(FitKeyword keyword) {
        return new FitKeywordBody(
                keyword.term(), keyword.alsoAs(), ApiKeys.of(keyword.importance()), keyword.vacancyQuote());
    }
}
