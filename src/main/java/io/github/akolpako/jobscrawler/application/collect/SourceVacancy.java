package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.domain.vacancy.SourceRef;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** A stored vacancy with its reference on the source being collected. */
record SourceVacancy(Vacancy vacancy, SourceRef ref) {

    String externalId() {
        return ref.externalId();
    }

    /** @return {@code null} when the source does not give the date */
    @Nullable
    LocalDate postedAt() {
        return ref.postedAt();
    }

    Instant lastSeenAt() {
        return ref.lastSeenAt();
    }
}
