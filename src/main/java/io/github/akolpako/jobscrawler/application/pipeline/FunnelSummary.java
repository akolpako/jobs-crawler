package io.github.akolpako.jobscrawler.application.pipeline;

import io.github.akolpako.jobscrawler.application.port.in.pipeline.Funnel;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Funnel.Branch;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Funnel.BranchKey;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Funnel.StepKey;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyTrace;
import io.github.akolpako.jobscrawler.domain.vacancy.ClosedReason;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The funnel of all time from the vacancies in their current status. A vacancy the employer closed or the user
 * rejected stops at the step of the status it left; a closed one whose history does not say stops at the first step.
 * One closed because no search showed it has its own branch there, apart from those the employer closed.
 */
final class FunnelSummary {

    /** The steps of a vacancy that was shortlisted: rejected or closed from them, it stops at Shortlisted. */
    private static final Set<VacancyStatus> SHORTLISTED =
            Set.of(VacancyStatus.SHORTLISTED, VacancyStatus.PREPARING, VacancyStatus.PREPARED, VacancyStatus.APPLIED);

    private FunnelSummary() {}

    /**
     * @param traced         the vacancies the pipeline looks at one by one; the rejected, closed and new ones among them
     * @param companyBlocked vacancies {@code filtered} because the company is blocked
     * @param cardFiltered   vacancies {@code filtered} by their card, which never had a text
     */
    static Funnel of(
            List<VacancyTrace> traced, Map<VacancyStatus, Integer> byStatus, int companyBlocked, int cardFiltered) {
        Map<StepKey, Map<BranchKey, Integer>> branches = new EnumMap<>(StepKey.class);
        put(branches, StepKey.FOUND, BranchKey.PENDING, count(byStatus, VacancyStatus.DISCOVERED));
        put(branches, StepKey.FOUND, BranchKey.TITLE_REJECTED, count(byStatus, VacancyStatus.TITLE_REJECTED));
        put(branches, StepKey.FOUND, BranchKey.COMPANY_BLOCKED, companyBlocked);
        put(branches, StepKey.FOUND, BranchKey.CARD_FILTERED, cardFiltered);
        put(branches, StepKey.FOUND, BranchKey.MERGED, count(byStatus, VacancyStatus.MERGED));
        put(branches, StepKey.FOUND, BranchKey.CLOSED, 0);
        put(branches, StepKey.FOUND, BranchKey.UNSEEN, 0);
        put(
                branches,
                StepKey.LOADED,
                BranchKey.FILTERED,
                count(byStatus, VacancyStatus.FILTERED) - companyBlocked - cardFiltered);
        put(
                branches,
                StepKey.LOADED,
                BranchKey.TO_EVALUATE,
                count(byStatus, VacancyStatus.FETCHED) + count(byStatus, VacancyStatus.PASSED));
        put(branches, StepKey.LOADED, BranchKey.CLOSED, 0);
        put(branches, StepKey.RATED, BranchKey.NEW, 0);
        put(branches, StepKey.RATED, BranchKey.WATCHED, 0);
        put(branches, StepKey.RATED, BranchKey.REJECTED, 0);
        put(branches, StepKey.RATED, BranchKey.CLOSED, 0);
        put(
                branches,
                StepKey.SHORTLISTED,
                BranchKey.TO_APPLY,
                count(byStatus, VacancyStatus.SHORTLISTED)
                        + count(byStatus, VacancyStatus.PREPARING)
                        + count(byStatus, VacancyStatus.PREPARED));
        put(branches, StepKey.SHORTLISTED, BranchKey.REJECTED, 0);
        put(branches, StepKey.SHORTLISTED, BranchKey.CLOSED, 0);
        for (VacancyTrace trace : traced) {
            place(branches, trace);
        }
        int all = byStatus.values().stream().mapToInt(Integer::intValue).sum();
        return new Funnel(steps(branches, all));
    }

    private static void place(Map<StepKey, Map<BranchKey, Integer>> branches, VacancyTrace trace) {
        switch (trace.status()) {
            case NEW -> add(branches, StepKey.RATED, trace.watched() ? BranchKey.WATCHED : BranchKey.NEW);
            case REJECTED -> add(branches, rejectedAt(trace), BranchKey.REJECTED);
            case CLOSED -> placeClosed(branches, trace);
            default -> {
                // Counted by status above, or in the last step.
            }
        }
    }

    private static void placeClosed(Map<StepKey, Map<BranchKey, Integer>> branches, VacancyTrace trace) {
        if (trace.history().getLast().closedReason() == ClosedReason.UNSEEN) {
            add(branches, StepKey.FOUND, BranchKey.UNSEEN);
        } else {
            add(branches, closedAt(PipelineService.closedFrom(trace)), BranchKey.CLOSED);
        }
    }

    private static StepKey rejectedAt(VacancyTrace trace) {
        VacancyStatus from = trace.history().getLast().from();
        return from != null && SHORTLISTED.contains(from) ? StepKey.SHORTLISTED : StepKey.RATED;
    }

    private static StepKey closedAt(@Nullable VacancyStatus from) {
        if (from == null) {
            return StepKey.FOUND;
        }
        return switch (from) {
            case FETCHED, PASSED -> StepKey.LOADED;
            case NEW -> StepKey.RATED;
            case SHORTLISTED, PREPARING, PREPARED, APPLIED, REJECTED -> StepKey.SHORTLISTED;
            case DISCOVERED, TITLE_REJECTED, FILTERED, CLOSED, MERGED -> StepKey.FOUND;
        };
    }

    /** Each step holds what the one before it held less that one's branches. */
    private static List<Funnel.Step> steps(Map<StepKey, Map<BranchKey, Integer>> branches, int all) {
        List<Funnel.Step> steps = new ArrayList<>();
        int count = all;
        for (StepKey key : StepKey.values()) {
            List<Branch> left = branches.getOrDefault(key, Map.of()).entrySet().stream()
                    .map(entry -> new Branch(entry.getKey(), entry.getValue()))
                    .toList();
            steps.add(new Funnel.Step(key, count, left));
            count -= left.stream().mapToInt(Branch::count).sum();
        }
        return steps;
    }

    private static void put(Map<StepKey, Map<BranchKey, Integer>> branches, StepKey step, BranchKey key, int count) {
        branches.computeIfAbsent(step, any -> new EnumMap<>(BranchKey.class)).put(key, count);
    }

    private static void add(Map<StepKey, Map<BranchKey, Integer>> branches, StepKey step, BranchKey key) {
        branches.computeIfAbsent(step, any -> new EnumMap<>(BranchKey.class)).merge(key, 1, Integer::sum);
    }

    private static int count(Map<VacancyStatus, Integer> byStatus, VacancyStatus status) {
        return byStatus.getOrDefault(status, 0);
    }
}
