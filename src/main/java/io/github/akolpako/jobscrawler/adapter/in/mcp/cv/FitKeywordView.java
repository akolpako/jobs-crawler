package io.github.akolpako.jobscrawler.adapter.in.mcp.cv;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitKeyword;
import java.util.List;

record FitKeywordView(String term, List<String> alsoAs, String importance, String vacancyQuote) {

    static FitKeywordView from(FitKeyword keyword) {
        return new FitKeywordView(
                keyword.term(), keyword.alsoAs(), McpKeys.of(keyword.importance()), keyword.vacancyQuote());
    }
}
