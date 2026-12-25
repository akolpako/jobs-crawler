package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.model.RunMeter;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.BuiltInTake;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluateUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.domain.model.CostProfile;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.StepTokens;
import io.github.akolpako.jobscrawler.domain.run.RefusedVacancy;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * The batches of one stage of one run: it takes them up to the limits of the run, a batch no larger than what is left
 * of the limit by money pays for, a whole company included, counts what it took and what was submitted, and gives up on a vacancy by putting it
 * back in the queue at once and passing it over from then on.
 */
final class StageBatches {

    /**
     * The most time a batch may take with its corrections and the pauses before retries; then it goes back to the
     * queue, well before its lease of 30 minutes runs out.
     */
    static final Duration BATCH_TIME = Duration.ofMinutes(25);

    private final EvaluationStage stage;
    private final RunMeter meter;
    private final EvaluateUseCase evaluation;
    private final ModelRef model;
    private final Function<CostProfile, StepTokens> step;
    private final @Nullable BigDecimal spentAtStart;
    private final Set<String> excluded;
    private final AtomicInteger taken = new AtomicInteger();
    private final AtomicBoolean outOfMoney = new AtomicBoolean();

    /**
     * @param excluded the vacancies runs gave up on with the active criteria; it grows by those given up on here, and
     *     by the keys of the spellings of places given up on
     */
    private int perStage() {
        return Objects.requireNonNull(meter.limits(), "a run of the evaluation has limits")
                .vacanciesPerStage();
    }

    StageBatches(
            EvaluationStage stage,
            RunMeter meter,
            EvaluateUseCase evaluation,
            StageModel priced,
            Set<String> excluded) {
        this.stage = stage;
        this.meter = meter;
        this.evaluation = evaluation;
        this.model = priced.model();
        this.step = priced.perVacancy();
        this.spentAtStart = meter.spent().orElse(null);
        this.excluded = excluded;
    }

    /**
     * Why the run must not take another batch: a stop, the limit of vacancies of the stage, or the limit by money,
     * reached or with too little left for one vacancy.
     *
     * @return empty when it may
     */
    Optional<StopReason> beforeBatch() {
        Optional<StopReason> stop = meter.beforeCall();
        if (stop.isPresent()) {
            return stop;
        }
        if (taken.get() >= perStage()) {
            return Optional.of(StopReason.LIMIT_VACANCIES);
        }
        return affordable(1) == 0 ? Optional.of(StopReason.LIMIT_COST) : Optional.empty();
    }

    /**
     * The next batch of at most {@code most} vacancies, within the limit of the stage and what is left of the limit by
     * money; a whole company may take it past the limit of the stage, never past the money left.
     *
     * @return empty when nothing waits or the first company waiting costs more than the money left: {@link #whyNone()}
     *     tells which
     */
    Optional<Batch> next(int most) {
        int byMoney = affordable(Integer.MAX_VALUE);
        if (byMoney == 0) {
            outOfMoney.set(true);
            return Optional.empty();
        }
        int size = Math.min(Math.min(most, perStage() - taken.get()), byMoney);
        try {
            Optional<Batch> batch =
                    evaluation.nextBatch(stage, size, model.model(), excluded, new BuiltInTake(meter.runId(), byMoney));
            if (batch.isPresent() && isEmpty(batch.get())) {
                outOfMoney.set(true);
                return Optional.empty();
            }
            batch.filter(found -> !found.vacancies().isEmpty())
                    .ifPresent(found -> took(found.vacancies().size()));
            return batch;
        } catch (CriteriaNotConfiguredException e) {
            return Optional.empty();
        }
    }

    /**
     * Why {@link #next(int)} found no batch.
     *
     * @return the limit by money when the first company waiting costs more than what is left of it; empty when nothing
     *     waits
     */
    Optional<StopReason> whyNone() {
        return outOfMoney.get() ? Optional.of(StopReason.LIMIT_COST) : Optional.empty();
    }

    /** When a batch taken now must be given back. */
    Instant deadline() {
        return meter.runs().now().plus(BATCH_TIME);
    }

    boolean overdue(Instant deadline) {
        return !meter.runs().now().isBefore(deadline);
    }

    /** Gives a call of a batch up once the batch is overdue or the user asked the run to stop. */
    CallCancel cancel(Instant deadline) {
        return () -> overdue(deadline) || meter.stopRequested();
    }

    /** Puts back every vacancy of the batch still without a verdict. */
    void release(Batch batch) {
        evaluation.release(batch.id(), List.of());
    }

    /** Puts back what the batch still holds and passes the spellings of {@code keys} over from then on. */
    void giveUpPlaces(Batch batch, Set<String> keys) {
        release(batch);
        excluded.addAll(keys);
    }

    /** Puts the vacancy back in the queue, records it in the run and passes it over from then on. */
    void refuse(Batch batch, String vacancyId, String reason) {
        evaluation.release(batch.id(), List.of(vacancyId));
        excluded.add(vacancyId);
        RunStage runStage = switch (stage) {
            case FILTER -> RunStage.FILTER;
            case RATING -> RunStage.RATING;
        };
        @Nullable
        Vacancy vacancy = batch.vacancies().stream()
                .filter(member -> idOf(member).equals(vacancyId))
                .findFirst()
                .orElse(null);
        RefusedVacancy refused = new RefusedVacancy(
                vacancyId,
                runStage,
                batch.criteria().version(),
                reason,
                vacancy == null ? null : vacancy.role(),
                vacancy == null ? null : vacancy.company());
        meter.change(run -> {
            run.refused(refused);
            run.addError(reason.startsWith("Vacancy ") ? reason : "Vacancy " + vacancyId + ": " + reason);
        });
    }

    /** Adds the vacancies a submission stored to the counter of the run. */
    void submitted(int vacancies) {
        meter.change(run -> run.count(
                RunCounters.evaluation(run.counters().taken(), run.counters().submitted() + vacancies, null)));
    }

    EvaluateUseCase evaluation() {
        return evaluation;
    }

    static String idOf(Vacancy vacancy) {
        return Objects.requireNonNull(vacancy.id(), "stored vacancy has no id");
    }

    /**
     * How many of {@code most} vacancies the money left pays for, each estimated at the larger of the cost profile and
     * what the stage spent so far per vacancy it took, the calls after its batches included.
     */
    private int affordable(int most) {
        return meter.affordable(model, step, spentPerVacancy(), most);
    }

    private BigDecimal spentPerVacancy() {
        BigDecimal atStart = spentAtStart;
        int vacancies = taken.get();
        if (atStart == null || vacancies == 0) {
            return BigDecimal.ZERO;
        }
        return meter.spent()
                .map(spent -> spent.subtract(atStart).divide(BigDecimal.valueOf(vacancies), MathContext.DECIMAL64))
                .orElse(BigDecimal.ZERO);
    }

    private static boolean isEmpty(Batch batch) {
        return batch.vacancies().isEmpty() && batch.places().spellings().isEmpty();
    }

    private void took(int vacancies) {
        taken.addAndGet(vacancies);
        meter.change(run -> run.count(RunCounters.evaluation(
                run.counters().taken() + vacancies, run.counters().submitted(), null)));
    }
}
