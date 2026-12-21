package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.application.port.in.company.ShownCompanies;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySummary;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param company the name of its stored company; the one the site gave while it has none
 * @param rules the hard rules that filtered it out; empty otherwise
 * @param marks keys of the agent's marks, other for its own words
 * @param flags keys of the system flags, such as quote_not_found
 */
record SummaryView(
        String id,
        @Nullable String company,
        String role,
        @Nullable String city,
        String status,
        List<SourceView> sources,
        AttrsView attrs,
        List<String> rules,
        List<String> marks,
        List<String> flags) {

    static SummaryView from(VacancySummary vacancy, ShownCompanies companies) {
        return new SummaryView(
                vacancy.id(),
                companies.nameOf(vacancy.companyId(), vacancy.company()),
                vacancy.role(),
                vacancy.city(),
                McpKeys.of(vacancy.status()),
                vacancy.sources().stream().map(SourceView::from).toList(),
                AttrsView.from(vacancy.attrs()),
                vacancy.ruleKeys(),
                vacancy.markKeys(),
                vacancy.flags());
    }
}
