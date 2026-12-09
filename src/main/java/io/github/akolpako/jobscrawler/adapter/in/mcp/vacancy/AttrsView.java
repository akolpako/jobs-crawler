package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import org.jspecify.annotations.Nullable;

public record AttrsView(
        @Nullable Integer salaryFrom,
        @Nullable Integer salaryTo,
        @Nullable String currency,
        @Nullable String language,
        @Nullable String workplace,
        @Nullable String employmentType) {

    public static AttrsView from(Attrs attrs) {
        return new AttrsView(
                attrs.salaryFrom(),
                attrs.salaryTo(),
                attrs.currency(),
                attrs.language(),
                attrs.workplace(),
                attrs.employmentType());
    }
}
