package io.github.akolpako.jobscrawler.application.port.in.onboarding;

import java.util.List;
import java.util.Objects;

/**
 * The answers of the onboarding, as given: the use case checks them part by part, so that a refusal names the part.
 *
 * @param language  the key of the main language
 * @param zone      the time zone of the browser; an empty or unknown one gives the zone of the first chosen
 *                  country that has a preset, else {@code UTC}
 * @param countries ISO 3166 codes of the countries to search in, at least one
 * @param keywords  what every chosen source searches for
 * @param titlePass the pass words of the title filter
 * @param titleFail the fail words of the title filter
 * @param schedule  whether collections start on their own
 */
public record Onboarding(
        String language,
        String zone,
        List<String> countries,
        List<String> keywords,
        List<String> titlePass,
        List<String> titleFail,
        CriteriaDraft criteria,
        List<SourceChoice> sources,
        boolean schedule) {

    public Onboarding {
        Objects.requireNonNull(language, "language");
        Objects.requireNonNull(zone, "zone");
        countries = List.copyOf(countries);
        keywords = List.copyOf(keywords);
        titlePass = List.copyOf(titlePass);
        titleFail = List.copyOf(titleFail);
        Objects.requireNonNull(criteria, "criteria");
        sources = List.copyOf(sources);
    }
}
