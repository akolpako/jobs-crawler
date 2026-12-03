package io.github.akolpako.jobscrawler.application.pipeline;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluateUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationActivity;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.Attention;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.RunFailed;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySearch;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyTrace;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.HardRule;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The evaluate stage of the pipeline. It runs while the agent holds a live lease, whatever its record says; the
 * problem is a failed latest run of a stage.
 */
public final class EvaluateSummary {

    /** The statuses of a rated vacancy: new, decided by the user or taken down. */
    private static final Set<VacancyStatus> RATED = EnumSet.of(
            VacancyStatus.NEW,
            VacancyStatus.SHORTLISTED,
            VacancyStatus.REJECTED,
            VacancyStatus.PREPARING,
            VacancyStatus.PREPARED,
            VacancyStatus.APPLIED,
            VacancyStatus.CLOSED);

    private final RunRepository runs;
    private final EvaluateUseCase evaluation;

    public EvaluateSummary(RunRepository runs, EvaluateUseCase evaluation) {
        this.runs = runs;
        this.evaluation = evaluation;
    }

    Pipeline.Evaluate summarize(
            List<VacancyTrace> all, Map<List<String>, Integer> filteredByRules, List<Attention> attention) {
        List<EvaluationActivity> activity = evaluation.activity();
        boolean problem = false;
        for (RunStage stage : List.of(RunStage.FILTER, RunStage.RATING)) {
            Optional<Run> last = runs.findLatest(stage);
            if (last.isPresent() && last.get().status() == RunStatus.FAILED) {
                attention.add(RunFailed.of(last.get()));
                problem = true;
            }
        }
        int waitingForFilter = 0;
        int waitingForRating = 0;
        int leased = 0;
        Instant lastSubmittedAt = null;
        for (EvaluationActivity stage : activity) {
            switch (stage.stage()) {
                case FILTER -> waitingForFilter = stage.waiting();
                case RATING -> waitingForRating = stage.waiting();
            }
            leased += stage.leased();
            Instant submitted = stage.lastSubmittedAt();
            if (submitted != null && (lastSubmittedAt == null || submitted.isAfter(lastSubmittedAt))) {
                lastSubmittedAt = submitted;
            }
        }
        return new Pipeline.Evaluate(
                leased > 0,
                problem,
                waitingForFilter,
                waitingForRating,
                leased,
                lastSubmittedAt,
                filtered(filteredByRules),
                byCriterion(filteredByRules),
                ratedByGroup(all));
    }

    /**
     * Rated vacancies still new or decided since, by band; those on the watch list make the group {@code watch}
     * instead of their band, as the list of Evaluate splits them.
     */
    private static Map<String, Integer> ratedByGroup(List<VacancyTrace> all) {
        Map<String, Integer> byGroup = new LinkedHashMap<>();
        for (Band band : Band.values()) {
            byGroup.put(band.key(), 0);
        }
        byGroup.put(VacancySearch.WATCH_GROUP, 0);
        for (VacancyTrace trace : all) {
            String group = trace.group();
            if (group != null && RATED.contains(trace.status())) {
                byGroup.merge(trace.watched() ? VacancySearch.WATCH_GROUP : group, 1, Integer::sum);
            }
        }
        return byGroup;
    }

    /** Vacancies the hard rules filtered out, each once; those of blocked companies belong to the collect stage. */
    private static int filtered(Map<List<String>, Integer> filteredByRules) {
        return filteredByRules.entrySet().stream()
                .filter(rules -> !rules.getKey().equals(List.of(HardRule.COMPANY_BLOCKED)))
                .mapToInt(Map.Entry::getValue)
                .sum();
    }

    /**
     * Vacancies filtered by each hard rule, most first; a vacancy counts under every rule it fails. Those of blocked
     * companies belong to the collect stage.
     */
    private static Map<String, Integer> byCriterion(Map<List<String>, Integer> filteredByRules) {
        Map<String, Integer> counts = new HashMap<>();
        filteredByRules.forEach((rules, vacancies) -> rules.stream()
                .filter(criterion -> !HardRule.COMPANY_BLOCKED.equals(criterion))
                .forEach(criterion -> counts.merge(criterion, vacancies, Integer::sum)));
        Map<String, Integer> byCriterion = new LinkedHashMap<>();
        counts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue()
                        .reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .forEach(entry -> byCriterion.put(entry.getKey(), entry.getValue()));
        return byCriterion;
    }
}
