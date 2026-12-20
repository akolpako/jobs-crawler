package io.github.akolpako.jobscrawler.application.port.in.config;

import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBadge;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.run.NextRun;
import java.net.URI;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * A source's config with what the UI shows next to it.
 *
 * @param badge         name, letter and colour the adapter declares; {@code null} when the source has no adapter
 * @param countries     the countries the site covers ({@code VacancySource.countries()}); empty for a site of the whole
 *                      world or without an adapter
 * @param termsUrl      the page of the site's terms of use; {@code null} when the source has no adapter or its adapter
 *                      declares none
 * @param requestsToday requests sent on the day of the pipeline ({@link PipelineCalendar}). While a run is going it
 *                      also counts what the run has reserved and not sent yet; a run that never ends, or cannot give
 *                      it back, leaves that counted
 * @param nextRun       when the next run may send requests and what holds it until then; {@code null} when it may
 *                      run now
 * @param limitsResetAt when the source's limits were last reset by hand; {@code null} when they never were
 * @param textsWaiting  vacancies of the source in {@code discovered}: those whose text a collection has yet to load
 */
public record SourceOverview(
        SourceConfig config,
        @Nullable SourceBadge badge,
        Set<String> countries,
        @Nullable URI termsUrl,
        int requestsToday,
        @Nullable NextRun nextRun,
        @Nullable Instant limitsResetAt,
        long textsWaiting) {

    public SourceOverview {
        Objects.requireNonNull(config, "config");
        countries = Set.copyOf(countries);
    }
}
