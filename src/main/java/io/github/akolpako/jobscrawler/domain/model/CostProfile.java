package io.github.akolpako.jobscrawler.domain.model;

import java.util.Objects;

/**
 * A typical run the cost of a tier is estimated on: how many units of each step it does and what one unit takes.
 *
 * @param vacancies   new vacancies, each through the filter and the places
 * @param rated       vacancies that reach the rating
 * @param briefs      companies that get a brief in a first run, when no company has one yet
 * @param laterBriefs companies that get a brief in a later run: only those new to the installation, as a brief
 *                    stays fresh for months
 * @param translated  vacancies that are translated
 */
public record CostProfile(
        int vacancies,
        int rated,
        int briefs,
        int laterBriefs,
        int translated,
        StepTokens filter,
        StepTokens rating,
        StepTokens brief,
        StepTokens translation) {

    public CostProfile {
        Objects.requireNonNull(filter, "filter");
        Objects.requireNonNull(rating, "rating");
        Objects.requireNonNull(brief, "brief");
        Objects.requireNonNull(translation, "translation");
        if (vacancies < 0 || rated < 0 || briefs < 0 || laterBriefs < 0 || translated < 0) {
            throw new IllegalArgumentException("negative count in the profile");
        }
    }
}
