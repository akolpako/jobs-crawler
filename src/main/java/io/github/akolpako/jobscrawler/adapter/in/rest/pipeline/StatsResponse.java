package io.github.akolpako.jobscrawler.adapter.in.rest.pipeline;

import io.github.akolpako.jobscrawler.application.port.in.pipeline.Stats;
import java.time.LocalDate;
import java.util.List;

/**
 * Numbers of a period for the Digest; days of the pipeline ({@code PipelineCalendar}), both ends included.
 * The fields follow {@link Stats}.
 */
public record StatsResponse(
        LocalDate from,
        LocalDate to,
        int found,
        int merged,
        int fetched,
        int passedFilters,
        int filteredOut,
        int cardFiltered,
        int shortlisted,
        int rejected,
        int applied,
        int appliedTotal,
        StatsFunnelBody funnel,
        List<StatsReasonBody> rejectReasons) {

    public static StatsResponse from(Stats stats) {
        Stats.Funnel funnel = stats.funnel();
        return new StatsResponse(
                stats.from(),
                stats.to(),
                stats.found(),
                stats.merged(),
                stats.fetched(),
                stats.passedFilters(),
                stats.filteredOut(),
                stats.cardFiltered(),
                stats.shortlisted(),
                stats.rejected(),
                stats.applied(),
                stats.appliedTotal(),
                new StatsFunnelBody(
                        funnel.found(),
                        funnel.passedTitle(),
                        funnel.fetched(),
                        funnel.passedFilters(),
                        funnel.shortlisted(),
                        funnel.applied()),
                stats.rejectReasons().stream()
                        .map(reason -> new StatsReasonBody(reason.key(), reason.label(), reason.count()))
                        .toList());
    }
}
