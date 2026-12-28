package io.github.akolpako.jobscrawler.adapter.in.rest.company;

import io.github.akolpako.jobscrawler.domain.company.Company;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param stale   older than three months; the agent writes it again
 * @param sources the web pages the search of the brief used; empty when none are kept
 * @param searchSuggestions HTML of the search provider to show with the brief, exactly as received; empty when the
 *     provider gives none. It is untrusted: a client shows it only isolated, as in a sandboxed frame without scripts
 *     of its own origin, never inside its own page
 */
record CompanyBriefBody(
        String text,
        LocalDate checkedAt,
        boolean stale,
        List<BriefSourceBody> sources,

        @Schema(description = "HTML of the search provider, as received. Untrusted: show it only in an isolated frame")
        List<String> searchSuggestions) {

    static @Nullable CompanyBriefBody from(Company.@Nullable Brief brief, LocalDate today) {
        return brief == null
                ? null
                : new CompanyBriefBody(
                        brief.text(),
                        brief.checkedAt(),
                        brief.stale(today),
                        brief.sources().stream().map(BriefSourceBody::from).toList(),
                        brief.searchSuggestions());
    }
}
