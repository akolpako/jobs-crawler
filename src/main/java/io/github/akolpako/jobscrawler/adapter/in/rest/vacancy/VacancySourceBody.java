package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.domain.vacancy.SourceRef;
import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

public record VacancySourceBody(
        String source,
        String externalId,
        String url,
        @Nullable LocalDate postedAt,
        Instant lastSeenAt) {

    public static VacancySourceBody from(SourceRef ref) {
        return new VacancySourceBody(ref.source(), ref.externalId(), ref.url(), ref.postedAt(), ref.lastSeenAt());
    }
}
