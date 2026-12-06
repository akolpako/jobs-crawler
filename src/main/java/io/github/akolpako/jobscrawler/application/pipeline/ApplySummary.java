package io.github.akolpako.jobscrawler.application.pipeline;

import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.Attention;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.ClosedInPreparation;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.CvMissing;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyTrace;
import io.github.akolpako.jobscrawler.application.tracker.ApplicationTally;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The stages after the review: preparing applications and sending them. A vacancy taken down while it was being
 * prepared needs the user's attention for a few days, and so do vacancies to apply to while no CV is uploaded.
 */
public final class ApplySummary {

    private static final Set<VacancyStatus> PREPARATION =
            EnumSet.of(VacancyStatus.SHORTLISTED, VacancyStatus.PREPARING, VacancyStatus.PREPARED);
    private static final Duration CLOSED_NOTICE = Duration.ofDays(ClosedInPreparation.CLOSED_DAYS);

    private final ApplicationTally applications;
    private final CvRepository cvs;
    private final Clock clock;

    public ApplySummary(ApplicationTally applications, CvRepository cvs, Clock clock) {
        this.applications = applications;
        this.cvs = cvs;
        this.clock = clock;
    }

    Pipeline.Prepare prepare(List<VacancyTrace> all, Map<VacancyStatus, Integer> byStatus, List<Attention> attention) {
        Instant now = clock.instant();
        int closed = 0;
        List<VacancyTrace> recent = new ArrayList<>();
        for (VacancyTrace trace : all) {
            if (trace.status() != VacancyStatus.CLOSED || !PREPARATION.contains(PipelineService.closedFrom(trace))) {
                continue;
            }
            closed++;
            if (trace.history().getLast().at().isAfter(now.minus(CLOSED_NOTICE))) {
                recent.add(trace);
            }
        }
        recent.stream()
                .sorted(Comparator.comparing((VacancyTrace trace) ->
                                trace.history().getLast().at())
                        .reversed())
                .forEach(trace -> attention.add(new ClosedInPreparation(
                        trace.id(),
                        trace.company(),
                        trace.role(),
                        trace.history().getLast().at())));
        int waiting = PREPARATION.stream()
                .mapToInt(status -> PipelineService.count(byStatus, status))
                .sum();
        if (waiting > 0 && cvs.find().isEmpty()) {
            attention.add(new CvMissing(waiting));
        }
        return new Pipeline.Prepare(
                PipelineService.count(byStatus, VacancyStatus.SHORTLISTED),
                PipelineService.count(byStatus, VacancyStatus.PREPARING),
                PipelineService.count(byStatus, VacancyStatus.PREPARED),
                closed);
    }

    Pipeline.Applied applied() {
        ApplicationTally.Count sent = applications.count();
        return new Pipeline.Applied(sent.total(), sent.thisMonth());
    }
}
