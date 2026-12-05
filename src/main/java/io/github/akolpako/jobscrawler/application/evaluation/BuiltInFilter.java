package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaChangedException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluateUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Submitted;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.UnknownBatchException;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.run.BuiltInCounters;
import io.github.akolpako.jobscrawler.domain.run.RefusedVacancy;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;

/**
 * The step of the hard rules and places of one run: a call of the small model per batch, its answer submitted as the
 * agent's would be. An answer the server does not take goes back to the model with the refusal, at most
 * {@value #CORRECTIONS} times; then the verdicts are submitted one by one and the run gives up on the vacancies still
 * refused. A vacancy given up on goes back to the queue at once, so no lease of the run runs out, and the run passes
 * it over from then on. Every batch the run drops is put back the same way.
 */
final class BuiltInFilter {

    /** The most vacancies of one call. */
    static final int BATCH = 10;

    /** How many times an answer goes back to the model before the run gives up on what is still refused. */
    static final int CORRECTIONS = 2;

    private final RunMeter meter;
    private final BuiltInSteps steps;
    private final ModelTarget target;
    private final Set<String> excluded;
    private final AtomicInteger taken = new AtomicInteger();

    /** @param excluded the vacancies runs gave up on with the active criteria; the step adds those it gives up on */
    BuiltInFilter(RunMeter meter, BuiltInSteps steps, ModelTarget target, Set<String> excluded) {
        this.meter = meter;
        this.steps = steps;
        this.target = target;
        this.excluded = excluded;
    }

    /**
     * Filters batch after batch.
     *
     * @return why the run must end; empty when nothing is left to filter
     * @throws ProviderException when the provider gave no answer; the batch is put back first
     */
    Optional<StopReason> run() {
        int limit = meter.limits().vacanciesPerStage();
        while (true) {
            Optional<StopReason> stop = meter.beforeCall();
            if (stop.isPresent()) {
                return stop;
            }
            if (taken.get() >= limit) {
                return Optional.of(StopReason.LIMIT_VACANCIES);
            }
            Optional<Batch> next = nextBatch(Math.min(BATCH, limit - taken.get()));
            if (next.isEmpty()) {
                return Optional.empty();
            }
            Optional<StopReason> ended = filter(next.get());
            if (ended.isPresent()) {
                return ended;
            }
        }
    }

    private Optional<Batch> nextBatch(int size) {
        try {
            Optional<Batch> batch = evaluate().nextBatch(EvaluationStage.FILTER, size, target.model(), excluded);
            batch.filter(found -> !found.vacancies().isEmpty()).ifPresent(found -> {
                taken.addAndGet(found.vacancies().size());
                meter.change(run -> run.count(RunCounters.evaluation(
                        run.counters().taken() + found.vacancies().size(),
                        run.counters().submitted())));
            });
            return batch;
        } catch (CriteriaNotConfiguredException e) {
            return Optional.empty();
        }
    }

    /** Asks the model and submits its answer, correcting it while the server refuses it. */
    private Optional<StopReason> filter(Batch batch) {
        List<ModelCorrection> corrections = new ArrayList<>();
        while (true) {
            Optional<StopReason> stop = meter.beforeCall();
            if (stop.isPresent()) {
                evaluate().release(batch.id(), List.of());
                return stop;
            }
            FilterReply reply = ask(batch, corrections);
            if (reply == null) {
                return Optional.empty();
            }
            String problem = problemOf(batch, reply);
            if (problem == null) {
                return Optional.empty();
            }
            if (corrections.size() == CORRECTIONS) {
                giveUp(batch, reply, problem);
                return Optional.empty();
            }
            corrections.add(new ModelCorrection(reply.answer(), problem));
        }
    }

    /**
     * One call to the model, its usage recorded.
     *
     * @return {@code null} when the batch alone was too large for the provider: the run gave up on its vacancy
     */
    private @Nullable FilterReply ask(Batch batch, List<ModelCorrection> corrections) {
        try {
            FilterReply reply = steps.model()
                    .filter(new FilterCall(
                            target,
                            steps.guides().guide(EvaluationStage.FILTER),
                            steps.language(),
                            batch,
                            corrections));
            meter.used(target, reply.usage());
            return reply;
        } catch (ProviderException e) {
            if (e.failure() == ProviderFailure.TOO_LARGE && batch.vacancies().size() == 1) {
                refuse(batch, idOf(batch.vacancies().getFirst()), "The provider refused the request as too large");
                return null;
            }
            evaluate().release(batch.id(), List.of());
            throw e;
        }
    }

    /**
     * Submits the answer.
     *
     * @return what to tell the model when the server did not take it; {@code null} when it took it, or when the batch
     *     is gone (the criteria changed or the lease ran out)
     */
    private @Nullable String problemOf(Batch batch, FilterReply reply) {
        return switch (reply) {
            case FilterReply.Malformed malformed -> malformed.problem();
            case FilterReply.Answered answered -> {
                List<String> missing = missing(batch, answered.verdicts());
                yield missing.isEmpty()
                        ? submit(batch, answered.verdicts(), answered.places())
                        : "Give one verdict for every vacancy of the batch; missing: " + missing;
            }
        };
    }

    private @Nullable String submit(Batch batch, List<FilterSubmission> verdicts, List<SpellingAnswer> places) {
        try {
            count(evaluate().submitFilter(batch.id(), verdicts, places));
            return null;
        } catch (InvalidValueException e) {
            return String.valueOf(e.getMessage());
        } catch (CriteriaChangedException | UnknownBatchException e) {
            return null;
        }
    }

    /**
     * Submits what the server takes of the last answer verdict by verdict and gives up on every vacancy left without
     * one. Nothing is given up on when the batch is gone meanwhile.
     */
    private void giveUp(Batch batch, FilterReply reply, String problem) {
        Set<String> settled = new HashSet<>();
        if (reply instanceof FilterReply.Answered answered && !submitOneByOne(batch, answered, settled)) {
            return;
        }
        batch.vacancies().stream()
                .map(BuiltInFilter::idOf)
                .filter(id -> !settled.contains(id))
                .forEach(id -> refuse(batch, id, problem));
    }

    /**
     * Submits each verdict on a vacancy of the batch alone, once, and gives up on those the server refuses; then the
     * answers on places.
     *
     * @param settled collects the vacancies that got a verdict or were given up on
     * @return {@code false} when the batch is gone meanwhile
     */
    private boolean submitOneByOne(Batch batch, FilterReply.Answered answered, Set<String> settled) {
        Set<String> inBatch =
                Set.copyOf(batch.vacancies().stream().map(BuiltInFilter::idOf).toList());
        for (FilterSubmission verdict : answered.verdicts()) {
            if (!inBatch.contains(verdict.vacancyId()) || !settled.add(verdict.vacancyId())) {
                continue;
            }
            try {
                count(evaluate().submitFilter(batch.id(), List.of(verdict), List.of()));
            } catch (InvalidValueException e) {
                refuse(batch, verdict.vacancyId(), String.valueOf(e.getMessage()));
            } catch (CriteriaChangedException | UnknownBatchException e) {
                return false;
            }
        }
        if (!answered.places().isEmpty()) {
            submit(batch, List.of(), answered.places());
        }
        return true;
    }

    private void refuse(Batch batch, String vacancyId, String reason) {
        evaluate().release(batch.id(), List.of(vacancyId));
        excluded.add(vacancyId);
        meter.change(run -> {
            run.refused(new RefusedVacancy(
                    vacancyId, RunStage.FILTER, batch.criteria().version(), reason));
            run.addError(reason.startsWith("Vacancy ") ? reason : "Vacancy " + vacancyId + ": " + reason);
        });
    }

    private void count(Submitted submitted) {
        int passed = (int) submitted.accepted().stream()
                .filter(vacancy -> vacancy.status() == VacancyStatus.PASSED)
                .count();
        int filtered = (int) submitted.accepted().stream()
                .filter(vacancy -> vacancy.status() == VacancyStatus.FILTERED)
                .count();
        int places = (int) submitted.places().stream()
                .filter(SpellingOutcome.Marked.class::isInstance)
                .count();
        meter.change(run -> {
            run.count(RunCounters.evaluation(
                    run.counters().taken(),
                    run.counters().submitted() + submitted.accepted().size()));
            run.counted(new BuiltInCounters(passed, filtered, places));
        });
    }

    private static List<String> missing(Batch batch, List<FilterSubmission> verdicts) {
        Set<String> given = Set.copyOf(
                verdicts.stream().map(FilterSubmission::vacancyId).distinct().toList());
        return batch.vacancies().stream()
                .map(BuiltInFilter::idOf)
                .filter(id -> !given.contains(id))
                .toList();
    }

    private EvaluateUseCase evaluate() {
        return steps.waiting().evaluation();
    }

    private static String idOf(Vacancy vacancy) {
        return Objects.requireNonNull(vacancy.id(), "stored vacancy has no id");
    }
}
