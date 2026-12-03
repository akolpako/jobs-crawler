package io.github.akolpako.jobscrawler.application.pipeline;

import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyTrace;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyTraces;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The review stage: the rated {@code new} vacancies by band, those on the watch list counted apart, and the possible
 * duplicates as Review lists them: a doubtful pair whose earlier vacancy is gone drops out there too.
 */
public final class ReviewSummary {

    private final VacancyTraces traces;

    public ReviewSummary(VacancyTraces traces) {
        this.traces = traces;
    }

    Pipeline.ReviewStage review(List<VacancyTrace> all, Map<VacancyStatus, Integer> byStatus) {
        Map<String, Integer> byGroup = new LinkedHashMap<>();
        for (Band band : Band.values()) {
            byGroup.put(band.key(), 0);
        }
        int watched = 0;
        int closed = 0;
        int duplicates = duplicates(all);
        for (VacancyTrace trace : all) {
            String group = trace.group();
            if (trace.status() == VacancyStatus.NEW && group != null) {
                if (trace.watched()) {
                    watched++;
                } else {
                    byGroup.merge(group, 1, Integer::sum);
                }
            }
            if (trace.status() == VacancyStatus.CLOSED && PipelineService.closedFrom(trace) == VacancyStatus.NEW) {
                closed++;
            }
        }
        return new Pipeline.ReviewStage(
                byGroup, watched, PipelineService.count(byStatus, VacancyStatus.REJECTED), closed, duplicates);
    }

    /**
     * Pairs waiting for the user whose earlier vacancy is still stored. A waiting pair is only in the statuses the
     * pipeline traces, while its earlier vacancy may be in any status.
     */
    private int duplicates(List<VacancyTrace> all) {
        List<String> earlier = all.stream()
                .map(ReviewSummary::waitingLink)
                .filter(Objects::nonNull)
                .map(DuplicateLink::vacancyId)
                .toList();
        Set<String> stored = traces.findStoredIds(Set.copyOf(earlier));
        return (int) earlier.stream().filter(stored::contains).count();
    }

    private static @Nullable DuplicateLink waitingLink(VacancyTrace trace) {
        DuplicateLink link = trace.duplicateOf();
        return link != null && link.waitsForUser(trace.status()) ? link : null;
    }
}
