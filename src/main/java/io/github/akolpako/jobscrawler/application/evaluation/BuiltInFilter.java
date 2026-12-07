package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.model.RunMeter;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaChangedException;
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
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The step of the hard rules and places of one run: a call of the small model per batch, its answer submitted as the
 * agent's would be. An answer the server does not take goes back to the model with the refusal, at most
 * {@value #CORRECTIONS} times; a verdict not in shape fails only its own vacancy, and only that vacancy goes back.
 * Then the verdicts are submitted one by one and the run gives up, each with its own reason, on the vacancies still
 * without one. A vacancy given up on goes back to the queue at once, so no lease of the run runs out, and the run passes
 * it over from then on. Every batch the run drops is put back the same way, and so is a batch still unsettled after
 * {@link StageBatches#BATCH_TIME}.
 */
final class BuiltInFilter {

    /** The most vacancies of one call. */
    static final int BATCH = 10;

    /** How many times an answer goes back to the model before the run gives up on what is still refused. */
    static final int CORRECTIONS = 2;

    private static final String MISSING = "Give one verdict for every vacancy of the batch; missing: ";

    private final RunMeter meter;
    private final BuiltInSteps steps;
    private final ModelTarget target;
    private final StageBatches batches;
    private final PassedInRun passedInRun;

    BuiltInFilter(RunMeter meter, BuiltInSteps steps, ModelTarget target, StepScope scope) {
        this.meter = meter;
        this.steps = steps;
        this.target = target;
        this.passedInRun = scope.passed();
        this.batches = new StageBatches(
                EvaluationStage.FILTER, meter, steps.waiting().evaluation(), target.model(), scope.excluded());
    }

    /**
     * Filters batch after batch.
     *
     * @return why the run must end; empty when nothing is left to filter
     * @throws ProviderException when the provider gave no answer; the batch is put back first
     */
    Optional<StopReason> run() {
        while (true) {
            Optional<StopReason> stop = batches.beforeBatch();
            if (stop.isPresent()) {
                return stop;
            }
            Optional<Batch> next = batches.next(BATCH);
            if (next.isEmpty()) {
                return Optional.empty();
            }
            Optional<StopReason> ended = filter(next.get());
            if (ended.isPresent()) {
                return ended;
            }
        }
    }

    /** Asks the model and submits its answer, correcting it while the server refuses it. */
    private Optional<StopReason> filter(Batch batch) {
        List<ModelCorrection> corrections = new ArrayList<>();
        Instant deadline = batches.deadline();
        ModelTarget asked = target.withCancel(batches.cancel(deadline));
        while (true) {
            Optional<StopReason> stop = meter.beforeCall();
            if (stop.isPresent() || batches.overdue(deadline)) {
                batches.release(batch);
                return stop;
            }
            FilterReply reply = ask(asked, batch, corrections);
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
     * @return {@code null} when the batch alone was too large for the provider: the run gave up on its vacancy; or
     *     when the call was given up while waiting to retry: the batch is put back
     */
    private @Nullable FilterReply ask(ModelTarget asked, Batch batch, List<ModelCorrection> corrections) {
        try {
            FilterReply reply = steps.model()
                    .filter(new FilterCall(
                            asked, steps.guides().guide(EvaluationStage.FILTER), steps.language(), batch, corrections));
            meter.used(target, reply.usage());
            return reply;
        } catch (ProviderException e) {
            if (e.failure() == ProviderFailure.TOO_LARGE && batch.vacancies().size() == 1) {
                batches.refuse(
                        batch,
                        StageBatches.idOf(batch.vacancies().getFirst()),
                        "The provider refused the request as too large");
                return null;
            }
            batches.release(batch);
            if (e.failure() == ProviderFailure.CANCELLED) {
                return null;
            }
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
            case FilterReply.Answered answered ->
                gaps(batch, answered)
                        .problem(MISSING)
                        .orElseGet(() -> submit(batch, answered.verdicts(), answered.places()));
        };
    }

    private @Nullable String submit(Batch batch, List<FilterSubmission> verdicts, List<SpellingAnswer> places) {
        try {
            count(evaluate().submitFilter(batch.id(), verdicts, places, Actor.BUILT_IN));
            return null;
        } catch (InvalidValueException e) {
            return String.valueOf(e.getMessage());
        } catch (CriteriaChangedException | UnknownBatchException e) {
            return null;
        }
    }

    /**
     * Submits what the server takes of the last answer verdict by verdict and gives up on every vacancy left without
     * one; the spellings of places it did not take are freed. Nothing is given up on when the batch is gone meanwhile.
     */
    private void giveUp(Batch batch, FilterReply reply, String problem) {
        Set<String> settled = new HashSet<>();
        AnswerGaps gaps = new AnswerGaps(List.of(), List.of());
        if (reply instanceof FilterReply.Answered answered) {
            if (!submitOneByOne(batch, answered, settled)) {
                return;
            }
            gaps = gaps(batch, answered);
        }
        AnswerGaps open = gaps;
        batch.vacancies().stream()
                .map(BuiltInFilter::idOf)
                .filter(id -> !settled.contains(id))
                .forEach(id -> batches.refuse(batch, id, open.reasonFor(id, problem)));
        batches.release(batch);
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
                count(evaluate().submitFilter(batch.id(), List.of(verdict), List.of(), Actor.BUILT_IN));
            } catch (InvalidValueException e) {
                batches.refuse(batch, verdict.vacancyId(), String.valueOf(e.getMessage()));
            } catch (CriteriaChangedException | UnknownBatchException e) {
                return false;
            }
        }
        if (!answered.places().isEmpty()) {
            submit(batch, List.of(), answered.places());
        }
        return true;
    }

    private void count(Submitted submitted) {
        List<Vacancy> passedNow = submitted.accepted().stream()
                .filter(vacancy -> vacancy.status() == VacancyStatus.PASSED)
                .toList();
        passedInRun.add(passedNow);
        int passed = passedNow.size();
        int filtered = (int) submitted.accepted().stream()
                .filter(vacancy -> vacancy.status() == VacancyStatus.FILTERED)
                .count();
        int places = (int) submitted.places().stream()
                .filter(SpellingOutcome.Marked.class::isInstance)
                .count();
        batches.submitted(submitted.accepted().size());
        meter.change(run -> run.counted(new BuiltInCounters(passed, filtered, places)));
    }

    private static AnswerGaps gaps(Batch batch, FilterReply.Answered answered) {
        Set<String> given = Set.copyOf(answered.verdicts().stream()
                .map(FilterSubmission::vacancyId)
                .distinct()
                .toList());
        return AnswerGaps.of(batch, given, answered.invalid());
    }

    private EvaluateUseCase evaluate() {
        return batches.evaluation();
    }

    private static String idOf(Vacancy vacancy) {
        return StageBatches.idOf(vacancy);
    }
}
