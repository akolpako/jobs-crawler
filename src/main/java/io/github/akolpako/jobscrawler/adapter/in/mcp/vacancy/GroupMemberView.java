package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpViews;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.RelatedVacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import org.jspecify.annotations.Nullable;

/**
 * Another vacancy of the group of similar vacancies, in short.
 *
 * @param kind     how it is tied to the group: {@code merged} into {@code linkedTo}, or linked to the earlier
 *                 vacancy {@code linkedTo} as {@code parallel}, {@code reposted} or {@code doubtful}; {@code null}
 *                 for the vacancy the others are tied to
 * @param linkedTo the vacancy it is merged into or linked to; {@code null} with {@code kind}
 */
record GroupMemberView(
        String id,
        String status,
        @Nullable String kind,
        @Nullable String linkedTo) {

    static GroupMemberView from(RelatedVacancy member) {
        Vacancy vacancy = member.vacancy();
        return new GroupMemberView(
                McpViews.idOf(vacancy),
                McpKeys.of(vacancy.status()),
                kindOf(vacancy),
                member.tiedTo().orElse(null));
    }

    private static @Nullable String kindOf(Vacancy vacancy) {
        if (vacancy.mergedInto().isPresent()) {
            return "merged";
        }
        DuplicateLink link = vacancy.duplicateOf();
        return link == null ? null : McpKeys.of(link.kind());
    }
}
