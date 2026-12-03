package io.github.akolpako.jobscrawler.adapter.in.mcp.duplicate;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpViews;
import io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy.SourceView;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** A vacancy in short, where it is posted. */
public record PostingView(
        String id,
        String role,
        @Nullable String company,
        @Nullable String city,
        String status,
        List<SourceView> sources) {

    public static PostingView from(Vacancy vacancy) {
        return new PostingView(
                McpViews.idOf(vacancy),
                vacancy.role(),
                vacancy.company(),
                vacancy.city(),
                McpKeys.of(vacancy.status()),
                vacancy.sources().stream().map(SourceView::from).toList());
    }
}
