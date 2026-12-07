package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * The vacancies the filter of one run passed, so that the rating of the same run counts a vacancy it decides on as
 * evaluated once. Belongs to one run.
 */
final class PassedInRun {

    private final Set<String> ids = new HashSet<>();

    void add(Collection<Vacancy> passed) {
        passed.forEach(vacancy -> ids.add(StageBatches.idOf(vacancy)));
    }

    /** How many of {@code decided} the filter of the run passed. */
    int among(Collection<Vacancy> decided) {
        return (int)
                decided.stream().filter(vacancy -> ids.contains(vacancy.id())).count();
    }
}
