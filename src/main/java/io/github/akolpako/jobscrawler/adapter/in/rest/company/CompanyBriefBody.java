package io.github.akolpako.jobscrawler.adapter.in.rest.company;

import io.github.akolpako.jobscrawler.domain.company.Company;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param stale   older than three months; the agent writes it again
 * @param sources the web pages the search of the brief used; empty when none are kept
 */
record CompanyBriefBody(String text, LocalDate checkedAt, boolean stale, List<BriefSourceBody> sources) {

    static @Nullable CompanyBriefBody from(Company.@Nullable Brief brief, LocalDate today) {
        return brief == null
                ? null
                : new CompanyBriefBody(
                        brief.text(),
                        brief.checkedAt(),
                        brief.stale(today),
                        brief.sources().stream().map(BriefSourceBody::from).toList());
    }
}
