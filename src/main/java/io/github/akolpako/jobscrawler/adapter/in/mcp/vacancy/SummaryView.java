package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySummary;
import java.util.List;
import org.jspecify.annotations.Nullable;

record SummaryView(
        String id,
        @Nullable String company,
        String role,
        @Nullable String city,
        String status,
        List<SourceView> sources,
        AttrsView attrs) {

    static SummaryView from(VacancySummary vacancy) {
        return new SummaryView(
                vacancy.id(),
                vacancy.company(),
                vacancy.role(),
                vacancy.city(),
                McpKeys.of(vacancy.status()),
                vacancy.sources().stream().map(SourceView::from).toList(),
                AttrsView.from(vacancy.attrs()));
    }
}
