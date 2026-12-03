package io.github.akolpako.jobscrawler.adapter.in.rest.company;

import io.github.akolpako.jobscrawler.domain.company.Company;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** @param stale older than three months; the agent writes it again */
record CompanyBriefBody(String text, LocalDate checkedAt, boolean stale) {

    static @Nullable CompanyBriefBody from(Company.@Nullable Brief brief, LocalDate today) {
        return brief == null ? null : new CompanyBriefBody(brief.text(), brief.checkedAt(), brief.stale(today));
    }
}
