package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.InvalidRequestException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySearch;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * The query parameters of the vacancy search; every absent or blank one matches everything.
 *
 * @param status    any of these statuses, repeat the parameter for several; {@code null} for every status
 * @param group     only those rated into this band, without those on the watch list, {@code watch} for the rated
 *                  ones on the watch list, or {@code rated} for every rated one; {@code null} for any
 * @param companyId only those of this company; {@code null} for any
 * @param source    only those found on this source; {@code null} for any
 * @param criterion only those this hard filter filtered out, {@code company_blocked} included; {@code null} for any
 * @param launchId  only those this start of the collector found; {@code null} for any
 * @param q         part of the role or the company, case ignored; {@code null} for no text condition
 */
record VacancySearchParams(
        @KeysOf(VacancyStatus.class) @Nullable List<String> status,
        @Nullable String group,
        @Nullable String companyId,
        @Nullable String source,
        @Nullable String criterion,
        @Nullable String launchId,
        @Nullable String q) {

    /** @throws InvalidRequestException when a status is not known */
    VacancySearch toSearch() {
        return new VacancySearch(
                statuses(),
                blankToNull(source),
                blankToNull(q),
                null,
                blankToNull(group),
                blankToNull(companyId),
                blankToNull(criterion),
                blankToNull(launchId),
                false);
    }

    private Set<VacancyStatus> statuses() {
        List<String> keys = status;
        if (keys == null) {
            return Set.of();
        }
        return keys.stream()
                .filter(key -> !key.isBlank())
                .map(key -> ApiKeys.parse(VacancyStatus.class, key, "status"))
                .collect(Collectors.toUnmodifiableSet());
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
