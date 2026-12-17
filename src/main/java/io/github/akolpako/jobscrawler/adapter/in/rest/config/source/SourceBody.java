package io.github.akolpako.jobscrawler.adapter.in.rest.config.source;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.config.SourceOverview;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBadge;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.run.NextRun;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The config of one source with what the UI shows next to it. The collector searches each keyword in each location;
 * without locations, each keyword without one.
 *
 * @param cardCheck     whether a model may judge the cards of this source before their texts are downloaded
 * @param adapter       whether this server has an adapter for the source; one without is never collected and
 *                      cannot be changed
 * @param badge         {@code null} when the source has no adapter
 * @param countries     ISO 3166 codes of the countries the site covers, sorted; empty for a site of the whole world
 *                      or without an adapter. A site of its own countries needs no location to stay in them
 * @param termsUrl      the page of the site's terms of use; {@code null} when the adapter declares none or the source
 *                      has no adapter
 * @param requestsToday requests reserved today, a day of the pipeline; reserved ones count as spent
 * @param nextRunAt     when the next run may send requests; {@code null} when it may run now
 * @param nextRunReason what holds the next run until {@code nextRunAt}: {@code interval}
 *                      ({@code limits.minIntervalMinutes}) or {@code blocked} (the cooldown after blocks);
 *                      {@code null} when it may run now
 * @param blockedInARow attempts in a row the site blocked, for {@code blocked}; {@code null} otherwise
 * @param blockedSearchPage the search page the latest of these blocks refused, counted from 1 within its query;
 *                      {@code null} when {@code nextRunReason} is not {@code blocked}, the refused request was not a
 *                      search or the page was not recorded
 * @param limitsResetAt when the source's limits were last reset by hand; {@code null} when they never were
 * @param textsWaiting vacancies of the source whose text is not loaded yet; a run loads at most
 *                      {@code limits.textsPerRun} of them, freshest first
 * @param version       the version to send back with a change
 */
record SourceBody(
        String id,
        boolean enabled,
        List<String> keywords,
        List<SourceLocationBody> locations,
        SourceLimitsBody limits,
        boolean cardCheck,
        boolean adapter,
        @Nullable SourceBadgeBody badge,
        List<String> countries,
        @Nullable URI termsUrl,
        int requestsToday,
        @Nullable Instant nextRunAt,
        @KeysOf(values = {"interval", "blocked"}) @Nullable String nextRunReason,
        @Nullable Integer blockedInARow,
        @Nullable Integer blockedSearchPage,
        @Nullable Instant limitsResetAt,
        long textsWaiting,
        long version) {

    static SourceBody from(SourceOverview overview) {
        SourceConfig config = overview.config();
        SourceBadge badge = overview.badge();
        NextRun next = overview.nextRun();
        return new SourceBody(
                config.id(),
                config.enabled(),
                config.keywords(),
                config.locations().stream().map(SourceLocationBody::from).toList(),
                SourceLimitsBody.from(config.limits()),
                config.cardCheck(),
                badge != null,
                badge == null ? null : new SourceBadgeBody(badge.name(), badge.letter(), badge.color()),
                overview.countries().stream().sorted().toList(),
                overview.termsUrl(),
                overview.requestsToday(),
                next == null ? null : next.at(),
                next == null ? null : reason(next),
                next instanceof NextRun.Blocked blocked ? blocked.inARow() : null,
                next instanceof NextRun.Blocked blocked ? blocked.searchPage() : null,
                overview.limitsResetAt(),
                overview.textsWaiting(),
                Objects.requireNonNull(config.version(), "stored source config has no version"));
    }

    private static String reason(NextRun next) {
        return switch (next) {
            case NextRun.Interval interval -> "interval";
            case NextRun.Blocked blocked -> "blocked";
        };
    }
}
