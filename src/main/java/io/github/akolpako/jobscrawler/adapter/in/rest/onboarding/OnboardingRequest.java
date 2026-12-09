package io.github.akolpako.jobscrawler.adapter.in.rest.onboarding;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.Onboarding;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The answers of the onboarding; a list the body omits is empty.
 *
 * @param zone      the time zone of the browser; an unknown one or none gives the zone of the first of
 *                  {@code countries} that has a preset, and {@code UTC} when none has
 * @param countries ISO 3166 codes of the countries to search in
 * @param keywords  what every chosen source searches for
 * @param sources   the sources to write; the others stay as stored
 */
record OnboardingRequest(
        @KeysOf(MainLanguage.class) @Nullable String language,
        @Nullable String zone,
        @Nullable List<String> countries,
        @Nullable List<String> keywords,
        @Nullable OnboardingTitleRules titleRules,
        @Nullable OnboardingCriteria criteria,
        @Nullable List<OnboardingSource> sources,
        @Nullable OnboardingSchedule schedule) {

    Onboarding toCommand() {
        OnboardingTitleRules rules = titleRules;
        OnboardingSchedule when = schedule;
        Boolean enabled = when == null ? null : when.enabled();
        return new Onboarding(
                Requests.required(language, "language"),
                zone == null ? "" : zone,
                orEmpty(countries),
                orEmpty(keywords),
                rules == null ? List.of() : orEmpty(rules.pass()),
                rules == null ? List.of() : orEmpty(rules.fail()),
                Requests.required(criteria, "criteria").toDraft(),
                orEmpty(sources).stream().map(OnboardingSource::toChoice).toList(),
                Boolean.TRUE.equals(enabled));
    }

    static <T> List<T> orEmpty(@Nullable List<T> list) {
        return list == null ? List.of() : list;
    }
}
