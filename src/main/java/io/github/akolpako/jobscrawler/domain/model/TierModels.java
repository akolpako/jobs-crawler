package io.github.akolpako.jobscrawler.domain.model;

import java.util.List;

/**
 * The ids a tier takes for each role, the preferred first: the target model, its predecessor in the same line, then
 * a model of the neighbouring tier.
 *
 * @param small the filter, the places and the translation
 * @param large the rating and the briefs
 */
public record TierModels(List<String> small, List<String> large) {

    public TierModels {
        small = List.copyOf(small);
        large = List.copyOf(large);
    }
}
