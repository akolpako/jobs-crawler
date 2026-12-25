package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ModelMode;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.run.BuiltInEvaluation;
import io.github.akolpako.jobscrawler.domain.run.BuiltInEvaluation.Progress;
import io.github.akolpako.jobscrawler.domain.run.RunTask;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What only a run of the built-in evaluation has.
 *
 * @param mode          {@code auto} when one preset gave every task its model
 * @param tier          the preset of every task; {@code null} when the tasks do not share one
 * @param tasks         what each task works with, in the order the run settled it; empty until the run chose its models,
 *                      and for a run that found none
 * @param small         the model of the task {@code hard_rules}; {@code null} until the run chose it, and for a run that
 *                      found no model
 * @param large         the model of the task {@code rating}; {@code null} as {@code small}
 * @param smallFallback whether the tier gave another model than the first of its list
 * @param smallInsteadOf the first model of the tier's list that {@code small} stands in for; {@code null} when it
 *     stands in for none, and for runs before the server kept it
 * @param largeInsteadOf the same for {@code large}
 * @param usage         by model, in the order of first use
 * @param costUsd       of every call together, in dollars; {@code null} when the price of a model used is unknown
 * @param passed        vacancies that passed the hard rules in this run
 * @param filtered      vacancies the hard rules rejected in this run
 * @param places        spellings of places answered in this run
 * @param rated         vacancies rated in this run
 * @param ratingRejected vacancies the rating of this run found failing a hard rule after all
 * @param briefs        briefs of companies this run wrote
 * @param briefsSkipped briefs a company needed and this run could not write, such as without a web search
 * @param translated    texts of vacancies this run translated, or found in the main language already
 * @param translationsSkipped texts that needed a translation and got none in this run
 * @param evaluated     vacancies the filter or the rating of this run decided on, each counted once
 * @param refused       vacancies the run gave up on; the agent evaluates them
 * @param stopRequested the user asked the run to stop; it ends after the call in progress
 * @param stopReason    why the run ended; {@code null} while it goes
 */
record BuiltInRunBody(
        @KeysOf(ProviderKind.class) String provider,
        @KeysOf(ModelMode.class) String mode,
        @KeysOf(ModelTier.class) @Nullable String tier,
        List<RunTaskBody> tasks,
        @Nullable String small,
        @Nullable String large,
        boolean smallFallback,
        boolean largeFallback,
        @Nullable String smallInsteadOf,
        @Nullable String largeInsteadOf,
        RunLimitsBody limits,
        List<RunUsageBody> usage,
        @Nullable BigDecimal costUsd,
        int passed,
        int filtered,
        int places,
        int rated,
        int ratingRejected,
        int briefs,
        int briefsSkipped,
        int translated,
        int translationsSkipped,
        int evaluated,
        List<RunRefusedBody> refused,
        boolean stopRequested,
        @KeysOf(StopReason.class) @Nullable String stopReason,
        @Nullable FailedTaskBody failed) {

    static BuiltInRunBody from(BuiltInEvaluation evaluation) {
        ModelTier tier = evaluation.tier();
        RunTask.Chosen small = evaluation.findModel(AiTask.HARD_RULES).orElse(null);
        RunTask.Chosen large = evaluation.findModel(AiTask.RATING).orElse(null);
        return new BuiltInRunBody(
                ApiKeys.of(evaluation.provider()),
                ApiKeys.of(tier == null ? ModelMode.MANUAL : ModelMode.AUTO),
                ApiKeys.ofNullable(tier),
                evaluation.tasks().stream().map(RunTaskBody::from).toList(),
                small == null ? null : small.model().model(),
                large == null ? null : large.model().model(),
                small != null && small.fallback(),
                large != null && large.fallback(),
                small == null ? null : small.insteadOf(),
                large == null ? null : large.insteadOf(),
                new RunLimitsBody(
                        evaluation.limits().vacanciesPerStage(),
                        evaluation.limits().costUsd()),
                evaluation.usage().stream().map(RunUsageBody::from).toList(),
                evaluation.costUsd(),
                evaluation.counters().passed(),
                evaluation.counters().filtered(),
                evaluation.counters().places(),
                evaluation.counters().rated(),
                evaluation.counters().ratingRejected(),
                evaluation.counters().briefs(),
                evaluation.counters().briefsSkipped(),
                evaluation.counters().translated(),
                evaluation.counters().translationsSkipped(),
                evaluation.counters().evaluated(),
                evaluation.refused().stream().map(RunRefusedBody::from).toList(),
                evaluation.stopRequested(),
                evaluation.progress() instanceof Progress.Ended ended ? ApiKeys.of(ended.reason()) : null,
                evaluation.findFailedTask().map(FailedTaskBody::from).orElse(null));
    }
}
