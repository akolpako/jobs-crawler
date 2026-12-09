package io.github.akolpako.jobscrawler.domain.onboarding;

import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateWords;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

/**
 * What the server writes from the presets of the chosen countries.
 *
 * @param zone            the zone of the first country by code, for a browser that gives none
 * @param companySuffixes the legal forms of companies of all the countries
 * @param duplicateWords  the default words of duplicates and the words of the countries
 */
public record PresetMerge(ZoneId zone, List<String> companySuffixes, DuplicateWords duplicateWords) {

    public PresetMerge {
        Objects.requireNonNull(zone, "zone");
        companySuffixes = List.copyOf(companySuffixes);
        Objects.requireNonNull(duplicateWords, "duplicateWords");
    }
}
