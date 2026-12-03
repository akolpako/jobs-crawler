package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.vacancy.StatusChange;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param rules the keys of the hard rules of a move to {@code filtered}; {@code null}, and so left out, on other moves
 *              and on older entries
 */
record ChangeView(
        Instant at,
        @Nullable String from,
        String to,
        String by,
        @Nullable List<String> rules) {

    static ChangeView from(StatusChange change) {
        return new ChangeView(
                change.at(),
                McpKeys.ofNullable(change.from()),
                McpKeys.of(change.to()),
                McpKeys.of(change.by()),
                change.rules().isEmpty() ? null : change.rules());
    }
}
