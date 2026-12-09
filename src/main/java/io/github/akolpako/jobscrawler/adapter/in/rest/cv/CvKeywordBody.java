package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.cv.CvKeyword;
import io.github.akolpako.jobscrawler.domain.cv.advice.KeywordImportance;
import org.jspecify.annotations.Nullable;

/** @param importance {@code null} for a word told by its shape */
record CvKeywordBody(
        String term,
        @KeysOf(KeywordImportance.class) @Nullable String importance,
        boolean found) {

    static CvKeywordBody from(CvKeyword keyword) {
        return new CvKeywordBody(keyword.term(), ApiKeys.ofNullable(keyword.importance()), keyword.found());
    }
}
