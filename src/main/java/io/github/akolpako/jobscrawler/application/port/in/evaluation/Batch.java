package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.place.SpellingBatch;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Vacancies leased to one agent. Nobody else gets them until the batch is submitted or the lease runs out.
 *
 * @param leasedUntil after this moment the unsubmitted vacancies go back to the queue and the batch is refused
 * @param criteria    the criteria the verdicts are made with
 * @param vacancies   with their texts, freshest first; a rating batch holds every waiting vacancy of its companies
 * @param companies   the stored companies of the vacancies, for the rating agent to see their briefs
 * @param places      the spellings of places a filter batch marks besides its vacancies, held under the same lease;
 *                    a filter batch may hold only these
 * @param located     what the cities of the vacancies stand for, by vacancy id; a vacancy left out stands for
 *                    nothing known
 */
public record Batch(
        String id,
        EvaluationStage stage,
        Instant leasedUntil,
        CriteriaVersion criteria,
        List<Vacancy> vacancies,
        List<Company> companies,
        SpellingBatch places,
        Map<String, CityPlaces> located) {

    public Batch {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(stage, "stage");
        Objects.requireNonNull(leasedUntil, "leasedUntil");
        Objects.requireNonNull(criteria, "criteria");
        vacancies = List.copyOf(vacancies);
        companies = List.copyOf(companies);
        Objects.requireNonNull(places, "places");
        located = Map.copyOf(located);
    }

    /** What the city of a vacancy of this batch stands for. */
    public CityPlaces placesOf(Vacancy vacancy) {
        return located.getOrDefault(vacancy.id(), CityPlaces.UNRECOGNISED);
    }
}
