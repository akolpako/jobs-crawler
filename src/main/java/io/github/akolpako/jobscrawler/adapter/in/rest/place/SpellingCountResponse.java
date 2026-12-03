package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import io.github.akolpako.jobscrawler.application.port.in.place.SpellingEntry;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import org.jspecify.annotations.Nullable;

/**
 * A spelling with its vacancies.
 *
 * @param vacancies how many vacancies, in any status, have a city of this spelling
 * @param example   the latest of them; {@code null} when there is none
 */
record SpellingCountResponse(
        SpellingBody spelling, long vacancies, @Nullable ExampleBody example) {

    static SpellingCountResponse from(SpellingEntry entry) {
        Vacancy example = entry.example();
        return new SpellingCountResponse(
                SpellingBody.from(entry.spelling()),
                entry.vacancies(),
                example == null ? null : ExampleBody.from(example));
    }
}
