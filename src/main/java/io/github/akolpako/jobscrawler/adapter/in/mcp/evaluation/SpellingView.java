package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpViews;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceCandidate;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingTask;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * A spelling of a place for the filter agent to mark.
 *
 * @param key       what the answer names
 * @param raw       the spelling as the site first wrote it
 * @param vacancies how many vacancies have it
 * @param example   the latest of them
 * @param candidates the places the server knows of the name; left out when there are none
 */
record SpellingView(
        String key,
        String raw,
        long vacancies,
        Example example,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<Candidate> candidates) {

    static SpellingView from(SpellingTask task) {
        Vacancy example = task.example();
        return new SpellingView(
                task.spelling().key(),
                task.spelling().raw(),
                task.vacancies(),
                new Example(
                        McpViews.idOf(example),
                        example.role(),
                        example.company(),
                        example.sources().getFirst().source(),
                        example.city()),
                task.candidates().stream().map(Candidate::from).toList());
    }

    /**
     * @param company {@code null} when the posting hides the employer
     * @param source  the site that wrote the spelling
     * @param city    the spelling as this vacancy has it
     */
    record Example(
            String id,
            String role,
            @Nullable String company,
            String source,
            @Nullable String city) {}

    /**
     * @param region     {@code null} for a region itself and for a town whose region is not known
     * @param country    its ISO 3166 code
     * @param population {@code null} when it is not known, and for a region
     * @param path       a path for {@code paths} of the answer
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Candidate(
            String name,
            @Nullable String region,
            String country,
            @Nullable Long population,
            List<Step> path) {

        static Candidate from(PlaceCandidate candidate) {
            return new Candidate(
                    candidate.name(),
                    candidate.region(),
                    candidate.country(),
                    candidate.population(),
                    candidate.path().stream().map(Step::from).toList());
        }
    }

    /** A step of a path, with the fields a step of the answer has. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Step(
            @Nullable String id,
            @Nullable String kind,
            @Nullable String code,
            @Nullable String name) {

        static Step from(PlaceStep step) {
            PlaceKind kind = step.kind();
            return new Step(
                    step.id(), kind == null ? null : kind.name().toLowerCase(Locale.ROOT), step.code(), step.name());
        }
    }
}
