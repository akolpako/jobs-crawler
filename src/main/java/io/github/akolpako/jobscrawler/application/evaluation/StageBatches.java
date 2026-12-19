package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.model.RunMeter;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluateUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.domain.run.RefusedVacancy;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;

/**
 * The batches of one stage of one run: it takes them up to the limit of the run, counts what it took and what was
 * submitted, and gives up on a vacancy by putting it back in the queue at once and passing it over from then on.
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
    private final String model;
    private final Set<String> excluded;
    private final AtomicInteger taken = new AtomicInteger();

    /** @param excluded the vacancies runs gave up on with the active criteria; it grows by those given up on here */
    private int perStage() {
        return Objects.requireNonNull(meter.limits(), "a run of the evaluation has limits")
                .vacanciesPerStage();
    }

    StageBatches(
            EvaluationStage stage, RunMeter meter, EvaluateUseCase evaluation, String model, Set<String> excluded) {
        this.stage = stage;
        this.meter = meter;
        this.evaluation = evaluation;
        this.model = model;
        this.excluded = excluded;
    }

    /**
     * Why the run must not take another batch: a stop, the limit by money or the limit of vacancies of the stage.
     *
     * @return empty when it may
     */
    Optional<StopReason> beforeBatch() {
        Optional<StopReason> stop = meter.beforeCall();
        if (stop.isPresent()) {
            return stop;
        }
        return taken.get() >= perStage() ? Optional.of(StopReason.LIMIT_VACANCIES) : Optional.empty();
    }

    /** The next batch of at most {@code most} vacancies, within the limit of the stage; empty when nothing waits. */
    Optional<Batch> next(int most) {
        int left = perStage() - taken.get();
        try {
            Optional<Batch> batch = evaluation.nextBatch(stage, Math.min(most, left), model, excluded, meter.runId());
            batch.filter(found -> !found.vacancies().isEmpty())
                    .ifPresent(found -> took(found.vacancies().size()));
            return batch;
        } catch (CriteriaNotConfiguredException e) {
            return Optional.empty();
        }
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

    private void took(int vacancies) {
        taken.addAndGet(vacancies);
        meter.change(run -> run.count(RunCounters.evaluation(
                run.counters().taken() + vacancies, run.counters().submitted(), null)));
    }
}
