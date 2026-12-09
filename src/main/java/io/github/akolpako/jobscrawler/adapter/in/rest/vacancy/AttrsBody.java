package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import org.jspecify.annotations.Nullable;

public record AttrsBody(
        @Nullable Integer salaryFrom,
        @Nullable Integer salaryTo,
        @Nullable String currency,
        @Nullable String language,
        @Nullable String workplace,
        @Nullable String employmentType) {

    public static AttrsBody from(Attrs attrs) {
        return new AttrsBody(
                attrs.salaryFrom(),
                attrs.salaryTo(),
                attrs.currency(),
                attrs.language(),
                attrs.workplace(),
                attrs.employmentType());
    }
}
