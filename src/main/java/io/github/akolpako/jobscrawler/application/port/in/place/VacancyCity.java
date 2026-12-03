package io.github.akolpako.jobscrawler.application.port.in.place;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The city of a vacancy and the places it was given.
 *
 * @param city {@code null} when the source does not give one
 */
public record VacancyCity(String vacancyId, @Nullable String city, List<String> placeIds) {

    public VacancyCity {
        Objects.requireNonNull(vacancyId, "vacancyId");
        placeIds = List.copyOf(placeIds);
    }
}
