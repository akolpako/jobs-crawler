package io.github.akolpako.jobscrawler.application.port.in.place;

import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import org.jspecify.annotations.Nullable;

/**
 * A spelling with its vacancies.
 *
 * @param vacancies how many vacancies, in any status, have a city of this spelling
 * @param example   the latest of them; {@code null} when there is none
 */
public record SpellingEntry(
        PlaceAlias spelling, long vacancies, @Nullable Vacancy example) {}
