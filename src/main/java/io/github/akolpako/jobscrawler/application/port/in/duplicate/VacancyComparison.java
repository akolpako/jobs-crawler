package io.github.akolpako.jobscrawler.application.port.in.duplicate;

import io.github.akolpako.jobscrawler.domain.duplicate.TextComparison;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.Objects;

/**
 * Two vacancies and their texts marked as the check for duplicates compares them; a vacancy without a text has no
 * chunks.
 */
public record VacancyComparison(Vacancy vacancy, Vacancy other, TextComparison texts) {

    public VacancyComparison {
        Objects.requireNonNull(vacancy, "vacancy");
        Objects.requireNonNull(other, "other");
        Objects.requireNonNull(texts, "texts");
    }
}
