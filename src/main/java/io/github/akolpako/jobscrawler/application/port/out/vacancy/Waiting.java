package io.github.akolpako.jobscrawler.application.port.out.vacancy;

import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.Objects;

/**
 * The vacancies of an evaluation queue that no live lease holds on {@code now}
 * ({@link io.github.akolpako.jobscrawler.domain.vacancy.Lease#live}).
 *
 * @param queue           the status the vacancies wait in
 * @param criteriaVersion the active criteria version: a lease made with another one is not live
 */
public record Waiting(VacancyStatus queue, int criteriaVersion, Instant now) {

    public Waiting {
        Objects.requireNonNull(queue, "queue");
        Objects.requireNonNull(now, "now");
    }
}
