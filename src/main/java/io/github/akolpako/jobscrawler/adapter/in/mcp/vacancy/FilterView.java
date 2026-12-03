package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param rules       the hard rules of a rejection, each with its quote; empty for a pass
 * @param unconfirmed the rules named whose quote is not in the vacancy, so they did not count
 * @param step        the evaluation step that judged the hard filters: {@code filter} or {@code rating}
 */
public record FilterView(String verdict, List<RuleView> rules, List<RuleView> unconfirmed, String step) {

    public static @Nullable FilterView from(@Nullable FilterResult filter) {
        return filter == null
                ? null
                : new FilterView(
                        McpKeys.of(filter.verdict()),
                        RuleView.listOf(filter.rules()),
                        RuleView.listOf(filter.unconfirmed()),
                        McpKeys.of(filter.step()));
    }
}
