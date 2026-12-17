package io.github.akolpako.jobscrawler.application.pipeline;

import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.AgentQueue;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.Attention;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.DuplicatesWaiting;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.PipelineUseCase;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyTrace;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyTraces;
import io.github.akolpako.jobscrawler.domain.vacancy.StatusChange;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** Builds the pipeline summary from the vacancies, the journal and the collect lock. Reading it changes nothing. */
public class PipelineService implements PipelineUseCase {

    /** The statuses of a vacancy still on its way to an application. */
    private static final Set<VacancyStatus> OPEN = Collections.unmodifiableSet(EnumSet.of(
            VacancyStatus.DISCOVERED,
            VacancyStatus.FETCHED,
            VacancyStatus.PASSED,
            VacancyStatus.NEW,
            VacancyStatus.SHORTLISTED,
            VacancyStatus.PREPARING,
            VacancyStatus.PREPARED));

    /**
     * The statuses whose vacancies the summaries look at one by one; the rest are only counted, the filtered ones by
     * their rules. Reading every vacancy made the pipeline slow, and most of them never pass the filters.
     */
    private static final Set<VacancyStatus> TRACED = Collections.unmodifiableSet(EnumSet.complementOf(EnumSet.of(
            VacancyStatus.DISCOVERED, VacancyStatus.TITLE_REJECTED, VacancyStatus.MERGED, VacancyStatus.FILTERED)));

    private final VacancyTraces traces;
    private final StageSummaries stages;
    private final Reminders reminders;

    public PipelineService(VacancyTraces traces, StageSummaries stages, Reminders reminders) {
        this.traces = traces;
        this.stages = stages;
        this.reminders = reminders;
    }

    @Override
    public Pipeline pipeline() {
        Map<VacancyStatus, Integer> byStatus = new EnumMap<>(VacancyStatus.class);
        byStatus.putAll(traces.countEachStatus());
        List<VacancyTrace> all = traces.findTraces(TRACED);
        List<Attention> attention = new ArrayList<>();

        Map<List<String>, Integer> filteredByRules = traces.countFilteredByRules();
        Pipeline.Collect collected = stages.collect().summarize(filteredByRules, byStatus, attention);
        Pipeline.Evaluate evaluated = stages.evaluate().summarize(all, filteredByRules, attention);
        Pipeline.ReviewStage review = stages.review().review(all, byStatus);
        Pipeline.Prepare prepare = stages.apply().prepare(all, byStatus, attention);
        if (review.duplicates() > 0) {
            attention.add(new DuplicatesWaiting(review.duplicates()));
        }
        reminders.addTo(attention);
        if (evaluated.waitingForAgent() > 0 && !evaluated.running()) {
            attention.add(new AgentQueue(evaluated.waitingForAgent()));
        }
        int open = OPEN.stream().mapToInt(status -> count(byStatus, status)).sum();
        return new Pipeline(
                collected,
                evaluated,
                review,
                prepare,
                stages.apply().applied(),
                attention,
                open,
                FunnelSummary.of(all, byStatus, collected.companyBlocked(), traces.countFilteredByCard()));
    }

    /** The status a closed vacancy was in before; {@code null} for a history that does not show it. */
    static @Nullable VacancyStatus closedFrom(VacancyTrace trace) {
        StatusChange last = trace.history().getLast();
        return last.to() == VacancyStatus.CLOSED ? last.from() : null;
    }

    static int count(Map<VacancyStatus, Integer> byStatus, VacancyStatus status) {
        return byStatus.getOrDefault(status, 0);
    }
}
