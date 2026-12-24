package io.github.akolpako.jobscrawler.application.port.in.place;

import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.List;
import java.util.Objects;

/**
 * A spelling handed to the agent to mark.
 *
 * @param vacancies how many vacancies compared for duplicates have a city of this spelling
 * @param example   the latest of them, for the agent to see the employer and the role
 * @param candidates the towns and regions the server's directory has of the name, larger first; empty unless it
 *                  cannot decide between them
 */
public record SpellingTask(PlaceAlias spelling, long vacancies, Vacancy example, List<PlaceCandidate> candidates) {

    public SpellingTask {
        Objects.requireNonNull(spelling, "spelling");
        Objects.requireNonNull(example, "example");
        candidates = List.copyOf(candidates);
    }
}
