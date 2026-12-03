package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import org.jspecify.annotations.Nullable;

/**
 * A mark of the agent: the key of a hard rule, or {@code other} with the agent's text.
 *
 * @param text {@code null} unless the key is {@code other}
 */
public record MarkView(String key, @Nullable String text) {

    public static MarkView from(Criteria.Mark mark) {
        return new MarkView(mark.key(), mark.text());
    }
}
