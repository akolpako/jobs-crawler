package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.model.RunMeter;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaChangedException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RatingSubmission;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Submitted;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.UnknownBatchException;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingReply;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.run.BuiltInCounters;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The step of the rating of one run: a call of the large model per batch, then the briefs its companies need, then,
 * when a brief found a recent red flag, the batch rated once more with it, the answer submitted as the agent's
 * would be, and then the translations of the vacancies it rated. An answer the server does not take goes back to the
 * model with the refusal, at most {@value BuiltInFilter#CORRECTIONS} times; a rating not in shape fails only its own
 * vacancy, and only that vacancy goes back. Then the ratings are submitted one by one and the run gives up, each with
 * its own reason, on the vacancies still without one. A batch still unsettled after {@link StageBatches#BATCH_TIME}
 * goes back to the queue.
 */
final class BuiltInRating {

    /** How many vacancies a batch is asked for; a batch keeps a company together, so it may hold more. */
    static final int BATCH = 10;

    private static final String MISSING = "Give one rating or rejection for every vacancy of the batch; missing: ";

    private final RunMeter meter;
    private final BuiltInSteps steps;
    private final ModelTarget target;
    private final StageBatches batches;
    private final RatingFollowUps followUps;
    private final PassedInRun passedInRun;
    private final List<Vacancy> accepted = new ArrayList<>();

    BuiltInRating(RunMeter meter, BuiltInSteps steps, ModelTarget target, StepScope scope, RatingFollowUps followUps) {
        this.meter = meter;
        this.steps = steps;
        this.target = target;
        this.followUps = followUps;
        this.passedInRun = scope.passed();
        this.batches = new StageBatches(
                EvaluationStage.RATING, meter, steps.waiting().evaluation(), target.model(), scope.excluded());
    }

    /**
     * Rates batch after batch.
     *
     * @return why the run must end; empty when nothing is left to rate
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
            Optional<StopReason> ended = rateOrRelease(next.get());
            if (ended.isPresent()) {
                return ended;
            }
        }
    }

    private Optional<StopReason> rateOrRelease(Batch batch) {
        Optional<StopReason> stop;
        try {
            stop = rate(batch);
        } catch (ProviderException e) {
            batches.release(batch);
            throw e;
        }
        List<Vacancy> rated = List.copyOf(accepted);
        accepted.clear();
        followUps.translations().translate(rated);
        return stop;
    }

    /**
     * Asks the model, writes the briefs after its first complete answer, asks once more when a brief found a red
     * flag, and submits, correcting the answer while the server refuses it.
     */
    private Optional<StopReason> rate(Batch batch) {
        List<ModelCorrection> corrections = new ArrayList<>();
        Batch asked = batch;
        boolean briefed = false;
        Instant deadline = batches.deadline();
        ModelTarget model = target.withCancel(batches.cancel(deadline));
        while (true) {
            Optional<StopReason> stop = meter.beforeCall();
            if (stop.isPresent() || batches.overdue(deadline)) {
                batches.release(batch);
                return stop;
            }
            RatingReply reply = ask(model, asked, corrections);
            if (reply == null) {
                return Optional.empty();
            }
            if (!briefed && complete(batch, reply)) {
                briefed = true;
                Batch flagged = flaggedByBriefs(batch, (RatingReply.Answered) reply);
                if (flagged != null) {
                    asked = flagged;
                    continue;
                }
            }
            if (settled(batch, reply, corrections)) {
                return Optional.empty();
            }
        }
    }

    /**
     * Writes the briefs the companies of the batch need.
     *
     * @return the batch with its companies read again, to rate once more, when a brief found a recent red flag and
     *     the run may make another call; {@code null} otherwise
     */
    private @Nullable Batch flaggedByBriefs(Batch batch, RatingReply.Answered answered) {
        Optional<Batch> flagged = followUps.briefs().write(batch, answered.ratings());
        return flagged.isPresent() && meter.beforeCall().isEmpty() ? flagged.get() : null;
    }

    /**
     * Submits the answer, or gives up on what is still refused after the last correction.
     *
     * @param corrections gets the answer and why it was not taken when the model may correct it
     * @return whether the batch is done with
     */
    private boolean settled(Batch batch, RatingReply reply, List<ModelCorrection> corrections) {
        String problem = problemOf(batch, reply);
        if (problem == null) {
            return true;
        }
        if (corrections.size() == BuiltInFilter.CORRECTIONS) {
            giveUp(batch, reply, problem);
            return true;
        }
        corrections.add(new ModelCorrection(reply.answer(), problem));
        return false;
    }

    /**
     * One call to the model, its usage recorded.
     *
     * @return {@code null} when the batch alone was too large for the provider: the run gave up on its vacancy; or
     *     when the call was given up while waiting to retry: the batch is put back
     */
    private @Nullable RatingReply ask(ModelTarget model, Batch batch, List<ModelCorrection> corrections) {
        try {
            RatingReply reply = steps.model()
                    .rate(new RatingCall(
                            model,
                            steps.guides().guide(EvaluationStage.RATING),
                            steps.language(),
                            batch,
                            steps.stores().calendar().today(),
                            duplicatesOf(batch),
                            corrections));
            meter.used(target, reply.usage());
            return reply;
        } catch (ProviderException e) {
            if (e.failure() == ProviderFailure.CANCELLED) {
                batches.release(batch);
                return null;
            }
            if (e.failure() != ProviderFailure.TOO_LARGE || batch.vacancies().size() != 1) {
                throw e;
            }
            batches.refuse(
                    batch,
                    StageBatches.idOf(batch.vacancies().getFirst()),
                    "The provider refused the request as too large");
            return null;
        }
    }

    /** The earlier vacancies the vacancies of the batch may repeat, those still stored. */
    private List<Vacancy> duplicatesOf(Batch batch) {
        return batch.vacancies().stream()
                .map(Vacancy::duplicateOf)
                .filter(Objects::nonNull)
                .map(DuplicateLink::vacancyId)
                .distinct()
                .map(id -> steps.stores().vacancies().findById(id))
                .flatMap(Optional::stream)
                .toList();
    }

    /**
     * Submits the answer.
     *
     * @return what to tell the model when the server did not take it; {@code null} when it took it, or when the batch
     *     is gone (the criteria changed or the lease ran out)
     */
    private @Nullable String problemOf(Batch batch, RatingReply reply) {
        return switch (reply) {
            case RatingReply.Malformed malformed -> malformed.problem();
            case RatingReply.Answered answered ->
                gaps(batch, answered).problem(MISSING).orElseGet(() -> submit(batch, answered.ratings()));
        };
    }

    private @Nullable String submit(Batch batch, List<RatingSubmission> ratings) {
        try {
            count(batches.evaluation().submitRating(batch.id(), ratings, Actor.BUILT_IN));
            return null;
        } catch (InvalidValueException e) {
            return String.valueOf(e.getMessage());
        } catch (CriteriaChangedException | UnknownBatchException e) {
            return null;
        }
    }

    /**
     * Submits each rating of the last answer alone, once, and gives up on every vacancy of the batch left without
     * one. Nothing is given up on when the batch is gone meanwhile.
     */
    private void giveUp(Batch batch, RatingReply reply, String problem) {
        Set<String> settled = new HashSet<>();
        AnswerGaps gaps = new AnswerGaps(List.of(), List.of());
        if (reply instanceof RatingReply.Answered answered) {
            if (!submitOneByOne(batch, answered, settled)) {
                return;
            }
            gaps = gaps(batch, answered);
        }
        AnswerGaps open = gaps;
        batch.vacancies().stream()
                .map(StageBatches::idOf)
                .filter(id -> !settled.contains(id))
                .forEach(id -> batches.refuse(batch, id, open.reasonFor(id, problem)));
    }

    /**
     * @param settled collects the vacancies that got a rating or were given up on
     * @return {@code false} when the batch is gone meanwhile
     */
    private boolean submitOneByOne(Batch batch, RatingReply.Answered answered, Set<String> settled) {
        Set<String> inBatch =
                Set.copyOf(batch.vacancies().stream().map(StageBatches::idOf).toList());
        for (RatingSubmission rating : answered.ratings()) {
            if (!inBatch.contains(rating.vacancyId()) || !settled.add(rating.vacancyId())) {
                continue;
            }
            try {
                count(batches.evaluation().submitRating(batch.id(), List.of(rating), Actor.BUILT_IN));
            } catch (InvalidValueException e) {
                batches.refuse(batch, rating.vacancyId(), String.valueOf(e.getMessage()));
            } catch (CriteriaChangedException | UnknownBatchException e) {
                return false;
            }
        }
        return true;
    }

    private void count(Submitted submitted) {
        int rated = (int) submitted.accepted().stream()
                .filter(vacancy -> vacancy.status() == VacancyStatus.NEW)
                .count();
        int rejected = (int) submitted.accepted().stream()
                .filter(vacancy -> vacancy.status() == VacancyStatus.FILTERED)
                .count();
        int passedInThisRun = passedInRun.among(submitted.accepted());
        accepted.addAll(submitted.accepted());
        batches.submitted(submitted.accepted().size());
        meter.change(run -> run.counted(BuiltInCounters.rating(rated, rejected, passedInThisRun)));
    }

    private static boolean complete(Batch batch, RatingReply reply) {
        return reply instanceof RatingReply.Answered answered
                && gaps(batch, answered).none();
    }

    private static AnswerGaps gaps(Batch batch, RatingReply.Answered answered) {
        Set<String> given = Set.copyOf(answered.ratings().stream()
                .map(RatingSubmission::vacancyId)
                .distinct()
                .toList());
        return AnswerGaps.of(batch, given, answered.invalid());
    }
}
