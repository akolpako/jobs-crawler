package io.github.akolpako.jobscrawler.adapter.out.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceCandidate;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * A candidate of a spelling, as the filter prompt carries it: the same JSON the agent reads in
 * {@code evaluation_next_batch}.
 *
 * @param region     {@code null} for a region itself and for a town whose region is not known
 * @param country    its ISO 3166 code
 * @param population {@code null} when it is not known, and for a region
 * @param path       a path for {@code paths} of the answer
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
record PromptCandidate(
        String name,
        @Nullable String region,
        String country,
        @Nullable Long population,
        List<Step> path) {

    static PromptCandidate from(PlaceCandidate candidate) {
        return new PromptCandidate(
                candidate.name(),
                candidate.region(),
                candidate.country(),
                candidate.population(),
                candidate.path().stream().map(Step::from).toList());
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
