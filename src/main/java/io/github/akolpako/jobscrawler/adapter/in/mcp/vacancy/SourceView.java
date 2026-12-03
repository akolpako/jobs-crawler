package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.domain.vacancy.SourceRef;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

public record SourceView(
        String source, String url, @Nullable LocalDate postedAt) {

    public static SourceView from(SourceRef ref) {
        return new SourceView(ref.source(), ref.url(), ref.postedAt());
    }
}
