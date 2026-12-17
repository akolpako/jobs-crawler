package io.github.akolpako.jobscrawler.application.pipeline;

import io.github.akolpako.jobscrawler.application.port.in.pipeline.Stats;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Stats.Funnel;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Stats.Reason;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.StatsUseCase;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyTrace;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyTraces;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.RejectReason;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.vacancy.StatusChange;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * Works the numbers out of the history of every vacancy; nothing is stored for them. A decision the user took back
 * later (shortlisted or rejected, then back to {@code new}) does not count.
 */
public class StatsService implements StatsUseCase {

    /** The decisions the user can take back to {@code new}. */
    private static final Set<VacancyStatus> TAKEN_BACK_FROM = Set.of(VacancyStatus.SHORTLISTED, VacancyStatus.REJECTED);

    private final VacancyTraces traces;
    private final ApplicationRepository applications;
    private final PipelineClock clock;

    public StatsService(VacancyTraces traces, ApplicationRepository applications, PipelineClock clock) {
        this.traces = traces;
        this.applications = applications;
        this.clock = clock;
    }

    @Override
    public Stats stats(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new InvalidValueException(PipelineRefusal.PERIOD_REVERSED.with(from.toString(), to.toString()));
        }
        ZoneId zone = clock.zone();
        Instant start = from.atStartOfDay(zone).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(zone).toInstant();
        Predicate<StatusChange> inPeriod =
                change -> !change.at().isBefore(start) && change.at().isBefore(end);
        List<VacancyTrace> stored = traces.findAllTraces();
        List<VacancyTrace> all = stored.stream()
                .filter(trace -> trace.status() != VacancyStatus.MERGED)
                .toList();
        int merged = (int) stored.stream()
                .filter(trace -> trace.status() == VacancyStatus.MERGED)
                .filter(trace -> inPeriod.test(trace.history().getFirst()))
                .count();

        List<VacancyTrace> found = all.stream()
                .filter(trace -> inPeriod.test(trace.history().getFirst()))
                .toList();
        Funnel funnel = new Funnel(
                found.size(),
                reached(found, VacancyStatus.DISCOVERED),
                reached(found, VacancyStatus.FETCHED),
                reached(found, VacancyStatus.PASSED),
                reached(found, VacancyStatus.SHORTLISTED),
                reached(found, VacancyStatus.APPLIED));

        List<Reason> reasons = all.stream()
                .filter(trace -> trace.status() == VacancyStatus.REJECTED && trace.rejectReason() != null)
                .filter(trace -> moved(trace, inPeriod, null, VacancyStatus.REJECTED))
                .collect(Collectors.groupingBy(trace -> String.valueOf(trace.rejectReason())))
                .entrySet()
                .stream()
                .sorted(Comparator.<Map.Entry<String, List<VacancyTrace>>>comparingInt(
                                entry -> -entry.getValue().size())
                        .thenComparing(Map.Entry::getKey))
                .map(entry -> new Reason(
                        entry.getKey(),
                        labelOf(entry.getKey(), entry.getValue()),
                        entry.getValue().size()))
                .toList();

        List<Application> sent = applications.findAll();
        int applied = (int) sent.stream()
                .filter(app ->
                        !app.appliedAt().isBefore(from) && !app.appliedAt().isAfter(to))
                .count();
        return new Stats(
                from,
                to,
                found.size(),
                merged,
                count(all, inPeriod, VacancyStatus.DISCOVERED, VacancyStatus.FETCHED),
                count(all, inPeriod, VacancyStatus.FETCHED, VacancyStatus.PASSED),
                count(all, inPeriod, VacancyStatus.FETCHED, VacancyStatus.FILTERED),
                count(all, inPeriod.and(StatsService::byRule), VacancyStatus.DISCOVERED, VacancyStatus.FILTERED),
                count(all, inPeriod, VacancyStatus.NEW, VacancyStatus.SHORTLISTED),
                count(all, inPeriod, null, VacancyStatus.REJECTED),
                applied,
                sent.size(),
                funnel,
                reasons);
    }

    /** The label the latest rejection stored with the key, or the key in words when none stored one. */
    private static String labelOf(String key, List<VacancyTrace> rejected) {
        return rejected.stream()
                .filter(trace -> trace.rejectLabel() != null)
                .max(Comparator.comparing(trace -> trace.history().getLast().at()))
                .map(VacancyTrace::rejectLabel)
                .orElseGet(() -> RejectReason.labelOf(key));
    }

    /**
     * Whether a hard rule made the move: a blocked company filters out a vacancy without a text too, and that is no
     * rejection by the card.
     */
    private static boolean byRule(StatusChange change) {
        return !change.rules().contains(Criteria.HardRule.COMPANY_BLOCKED);
    }

    /** Vacancies with a move to {@code to} in the period; from {@code from}, or from anywhere when it is null. */
    private static int count(
            List<VacancyTrace> all, Predicate<StatusChange> inPeriod, @Nullable VacancyStatus from, VacancyStatus to) {
        return (int)
                all.stream().filter(trace -> moved(trace, inPeriod, from, to)).count();
    }

    private static boolean moved(
            VacancyTrace trace, Predicate<StatusChange> inPeriod, @Nullable VacancyStatus from, VacancyStatus to) {
        return counted(trace.history())
                .anyMatch(change ->
                        change.to() == to && (from == null || change.from() == from) && inPeriod.test(change));
    }

    /** Vacancies that were ever in {@code status}, until now. */
    private static int reached(List<VacancyTrace> vacancies, VacancyStatus status) {
        return (int) vacancies.stream()
                .filter(trace -> counted(trace.history()).anyMatch(change -> change.to() == status))
                .count();
    }

    /** The changes of a history without the decisions taken back later. */
    private static Stream<StatusChange> counted(List<StatusChange> history) {
        return IntStream.range(0, history.size())
                .filter(at -> !takenBack(history, at))
                .mapToObj(history::get);
    }

    private static boolean takenBack(List<StatusChange> history, int at) {
        VacancyStatus decided = history.get(at).to();
        return TAKEN_BACK_FROM.contains(decided)
                && history.subList(at + 1, history.size()).stream()
                        .anyMatch(change -> change.to() == VacancyStatus.NEW);
    }
}
