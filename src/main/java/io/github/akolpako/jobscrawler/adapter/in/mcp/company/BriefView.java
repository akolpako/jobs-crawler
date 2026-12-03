package io.github.akolpako.jobscrawler.adapter.in.mcp.company;

import io.github.akolpako.jobscrawler.domain.company.Company;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** @param stale older than three months: write it again */
record BriefView(String text, LocalDate checkedAt, boolean stale) {

    static @Nullable BriefView from(Company.@Nullable Brief brief, LocalDate today) {
        return brief == null ? null : new BriefView(brief.text(), brief.checkedAt(), brief.stale(today));
    }
}
