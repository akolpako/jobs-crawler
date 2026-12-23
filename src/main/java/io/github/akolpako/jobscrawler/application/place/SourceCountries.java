package io.github.akolpako.jobscrawler.application.place;

import java.util.Map;
import java.util.Set;

/**
 * The countries whose vacancies each site has, by the id of its source; none for a site of the whole world, which
 * searches where its locations say.
 */
public record SourceCountries(Map<String, Set<String>> bySource) {

    public SourceCountries {
        bySource = Map.copyOf(bySource);
    }

    Set<String> of(String source) {
        return bySource.getOrDefault(source, Set.of());
    }
}
