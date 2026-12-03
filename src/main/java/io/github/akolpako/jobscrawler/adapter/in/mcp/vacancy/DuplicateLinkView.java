package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import org.jspecify.annotations.Nullable;

/**
 * The earlier vacancy this one may repeat.
 *
 * @param kind {@code doubtful} (another site, texts too different to merge), {@code parallel} (the same site, both
 *             listed: two hires) or {@code reposted} (the same site, the earlier one gone)
 */
public record DuplicateLinkView(String vacancyId, double similarity, String kind) {

    public static @Nullable DuplicateLinkView from(@Nullable DuplicateLink link) {
        return link == null
                ? null
                : new DuplicateLinkView(link.vacancyId(), link.similarity(), McpKeys.of(link.kind()));
    }
}
