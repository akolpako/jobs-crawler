package io.github.akolpako.jobscrawler.application.pipeline;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.BuiltInStatus;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluateUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationActivity;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RunBuiltInEvaluationUseCase;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.Attention;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.EvaluationFailed;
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
 * The evaluate stage of the pipeline. It runs while the agent holds a live lease, whatever its record says, or a run of
 * the built-in evaluation goes; the problem is a failed latest run of a stage or of the built-in evaluation.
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
    private final RunBuiltInEvaluationUseCase builtIn;

    public EvaluateSummary(RunRepository runs, EvaluateUseCase evaluation, RunBuiltInEvaluationUseCase builtIn) {
        this.runs = runs;
        this.evaluation = evaluation;
        this.builtIn = builtIn;
    }

    Pipeline.Evaluate summarize(
            List<VacancyTrace> all, Map<List<String>, Integer> filteredByRules, List<Attention> attention) {
        List<EvaluationActivity> activity = evaluation.activity();
        boolean problem = false;
        for (RunStage stage : List.of(RunStage.FILTER, RunStage.RATING)) {
            Optional<Run> last = runs.findLatest(stage);
            // A record a built-in run opened failed with it, and that run tells the failure itself.
            if (last.isPresent()
                    && last.get().status() == RunStatus.FAILED
                    && last.get().builtInRunId() == null) {
                attention.add(RunFailed.of(last.get()));
                problem = true;
            }
        }
        Optional<Run> lastBuiltIn = runs.findLatest(RunStage.EVALUATE);
        if (lastBuiltIn.isPresent() && lastBuiltIn.get().status() == RunStatus.FAILED) {
            attention.add(EvaluationFailed.of(lastBuiltIn.get()));
            problem = true;
        }
        BuiltInStatus going = builtIn.status(activity);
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
                leased > 0 || going.state() != BuiltInStatus.State.IDLE,
                problem,
                waitingForFilter,
                waitingForRating,
                leased,
                lastSubmittedAt,
                filtered(filteredByRules),
                byCriterion(filteredByRules),
                ratedByGroup(all),
                going);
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

    /**
     * Every {@code filtered} vacancy, each once, as the list of Evaluate shows them: those rejected by their card and
     * those of blocked companies too.
     */
    private static int filtered(Map<List<String>, Integer> filteredByRules) {
        return filteredByRules.values().stream().mapToInt(Integer::intValue).sum();
    }

    /**
     * Vacancies filtered by each hard rule, by their card or their text, most first; a vacancy counts under every
     * rule it fails. A blocked company is no rule of the criteria and gets no entry.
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
