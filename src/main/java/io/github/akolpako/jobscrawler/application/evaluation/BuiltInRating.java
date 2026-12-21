package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.evaluation.calls.BatchCalls;
import io.github.akolpako.jobscrawler.application.evaluation.calls.ModelCallRecorder;
import io.github.akolpako.jobscrawler.application.model.RunMeter;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RatingSubmission;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Submitted;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallError;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallErrorKind;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.PlacesOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingReply;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.model.CostProfile;
import io.github.akolpako.jobscrawler.domain.run.BuiltInCounters;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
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
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The step of the rating of one run: a call of the large model per batch, then the briefs its companies need, then,
 * when a brief found a recent red flag, the vacancies rated once more with it, the answer submitted as the agent's
 * would be, and then the translations of the vacancies it rated. Every rating the server takes is stored at once; only
 * the vacancies still open go back to the model with what is wrong, at most {@value BuiltInFilter#CORRECTIONS} times.
 * Then the run gives up, each with its own reason, on the vacancies still without a rating. A rating that lacks only
 * the quote of a minus goes back as well, but it is never lost: it is stored as it is once the batch ends without a
 * better one. A rating with a finding or a quote of a number it does not mark goes back too; when no correction is
 * left, it is taken without those entries. A batch still unsettled after {@link StageBatches#BATCH_TIME} goes back to
 * the queue.
 */
final class BuiltInRating {

    private static final Logger log = LoggerFactory.getLogger(BuiltInRating.class);

    /** How many vacancies a batch is asked for; a batch keeps a company together, so it may hold more. */
    static final int BATCH = 10;

    private static final String MISSING = "Give one rating or rejection for every vacancy of the batch; missing: ";

    private final RunMeter meter;
    private final BuiltInSteps steps;
    private final ModelTarget target;
    private final StageBatches batches;
    private final RatingFollowUps followUps;
    private final PassedInRun passedInRun;
    private final ModelCallRecorder calls;
    private final List<Vacancy> accepted = new ArrayList<>();

    BuiltInRating(RunMeter meter, BuiltInSteps steps, ModelTarget target, StepScope scope, RatingFollowUps followUps) {
        this.meter = meter;
        this.steps = steps;
        this.target = target;
        this.followUps = followUps;
        this.passedInRun = scope.passed();
        this.calls = scope.calls();
        this.batches = new StageBatches(
                EvaluationStage.RATING,
                meter,
                steps.waiting().evaluation(),
                new StageModel(target.model(), CostProfile::rating),
                scope.excluded());
    }

    /**
     * Rates batch after batch.
     *
     * @return why the run must end; empty when nothing is left to rate and no brief or translation was left unwritten
     *     for want of money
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
                return batches.whyNone().or(this::skippedForMoney);
            }
            Optional<StopReason> ended = rateOrRelease(next.get());
            if (ended.isPresent()) {
                return ended;
            }
        }
    }

    /** A brief or translation left unwritten because the money left did not pay for it ends the run at the limit. */
    private Optional<StopReason> skippedForMoney() {
        return followUps.skippedForMoney() ? Optional.of(StopReason.LIMIT_COST) : Optional.empty();
    }

    private Optional<StopReason> rateOrRelease(Batch batch) {
        OpenVacancies<RatingSubmission> open = allOpen(batch);
        Optional<StopReason> stop;
        try {
            stop = rate(batch, open);
        } catch (ProviderException e) {
            putBack(batch, open);
            translateBeforeFailing(e);
            throw e;
        }
        translateAccepted();
        return stop;
    }

    /** The ratings stored before the failure left the queue, so no later run would translate them. */
    private void translateBeforeFailing(ProviderException failure) {
        try {
            translateAccepted();
        } catch (ProviderException e) {
            failure.addSuppressed(e);
        }
    }

    private void translateAccepted() {
        List<Vacancy> rated = List.copyOf(accepted);
        accepted.clear();
        followUps.translations().translate(rated);
    }

    /**
     * Asks the model, writes the briefs its ratings need, asks once more when a brief found a red flag, and stores
     * what is right in the answer, asking again for the rest. Ratings made without a red flag found since are stored
     * only when the model gives no better ones. A rating that lacks only a quote is kept once the briefs of its answer
     * are written, so that one a new red flag speaks against is not among the kept.
     */
    private Optional<StopReason> rate(Batch batch, OpenVacancies<RatingSubmission> open) {
        List<ModelCorrection> corrections = new ArrayList<>();
        List<RatingSubmission> beforeRedFlag = new ArrayList<>();
        Set<String> briefed = new HashSet<>();
        Batch asked = batch;
        Instant deadline = batches.deadline();
        ModelTarget model = target.withCancel(batches.cancel(deadline));
        BatchCalls journal = calls.batch(EvaluationStage.RATING, batch.id(), target);
        while (true) {
            Optional<StopReason> stop = meter.beforeCall();
            if (stop.isPresent() || batches.overdue(deadline)) {
                putBack(batch, open);
                return stop;
            }
            RatingReply reply = ask(model, asked, corrections, open, journal);
            if (reply == null) {
                return Optional.empty();
            }
            List<RatingSubmission> given = ratingsOf(reply, open);
            Batch flagged = flaggedByBriefs(asked, given, briefed);
            if (flagged != null) {
                journal.setAside(openIds -> ratedAgain(reply, openIds));
                open.replaceKept(given);
                beforeRedFlag.addAll(0, given);
                corrections.clear();
                asked = onlyOpen(flagged, open);
                continue;
            }
            take(reply, open, journal);
            if (finished(open, corrections, beforeRedFlag)) {
                return Optional.empty();
            }
            corrections.add(correction(asked, reply, open));
        }
    }

    /**
     * The last answer the model is asked for: a rating of an open vacancy refused only for entries of numbers it does
     * not mark is taken without them.
     */
    private static RatingReply takingTrimmed(RatingReply reply, List<String> openIds) {
        if (!(reply instanceof RatingReply.Answered answered)) {
            return reply;
        }
        List<RatingReply.Trimmed> taken = answered.trimmed().stream()
                .filter(trimmed -> openIds.contains(trimmed.rating().vacancyId()))
                .toList();
        taken.forEach(trimmed -> log.warn(
                "Vacancy {}: no correction left, the rating is taken without the entries of numbers it does not"
                        + " mark: {}",
                trimmed.rating().vacancyId(),
                trimmed.dropped()));
        Set<String> ids =
                taken.stream().map(trimmed -> trimmed.rating().vacancyId()).collect(Collectors.toSet());
        return new RatingReply.Answered(
                Stream.concat(answered.ratings().stream(), taken.stream().map(RatingReply.Trimmed::rating))
                        .toList(),
                answered.usage(),
                answered.answer(),
                answered.invalid().stream()
                        .filter(part -> !ids.contains(part.id()))
                        .toList(),
                answered.unquoted(),
                List.of(),
                answered.stopReason(),
                answered.unnamed());
    }

    /** Leaves the batch before its end: what was kept is stored, the rest waits for another batch. */
    private void putBack(Batch batch, OpenVacancies<RatingSubmission> open) {
        open.storeKept();
        batches.release(batch);
    }

    private OpenVacancies<RatingSubmission> allOpen(Batch batch) {
        return new OpenVacancies<>(
                batches,
                batch,
                RatingSubmission::vacancyId,
                ratings -> count(batches.evaluation().submitRating(batch.id(), ratings, Actor.BUILT_IN)));
    }

    /** Stores what is left and gives up on the rest once nothing more is to be asked for this batch. */
    private static boolean finished(
            OpenVacancies<RatingSubmission> open,
            List<ModelCorrection> corrections,
            List<RatingSubmission> beforeRedFlag) {
        if (!open.gone() && !open.none() && corrections.size() < BuiltInFilter.CORRECTIONS) {
            return false;
        }
        open.storeKept();
        open.store(beforeRedFlag);
        open.giveUp();
        return true;
    }

    /** The ratings of the answer on open vacancies, those that lack only a quote included. */
    private static List<RatingSubmission> ratingsOf(RatingReply reply, OpenVacancies<RatingSubmission> open) {
        if (!(reply instanceof RatingReply.Answered answered)) {
            return List.of();
        }
        return open.onOpen(Stream.concat(answered.ratings().stream(), answered.unquoted().stream())
                .toList());
    }

    private static int returned(RatingReply reply) {
        return switch (reply) {
            case RatingReply.Malformed malformed -> 0;
            case RatingReply.Answered answered ->
                answered.ratings().size() + answered.invalid().size() + answered.unnamed();
        };
    }

    /** An answer set aside because a brief found a recent red flag: every vacancy still open is rated again. */
    private static CallOutcome ratedAgain(RatingReply reply, List<String> asked) {
        List<CallError> again = asked.stream()
                .map(id -> new CallError(
                        id, CallErrorKind.RED_FLAG, "A brief found a recent red flag of the company: rated again"))
                .toList();
        return new CallOutcome(asked, returned(reply), List.of(), again, List.of(), List.of(), PlacesOutcome.NONE);
    }

    private static void take(RatingReply reply, OpenVacancies<RatingSubmission> open, BatchCalls journal) {
        switch (reply) {
            case RatingReply.Malformed malformed -> open.malformed(malformed.problem());
            case RatingReply.Answered answered -> {
                open.keep(answered.unquoted());
                open.take(answered.ratings(), answered.invalid());
            }
        }
        journal.taken(openIds -> open.outcome(openIds, returned(reply)));
    }

    private static ModelCorrection correction(Batch asked, RatingReply reply, OpenVacancies<RatingSubmission> open) {
        boolean nothingKept = open.ids().size() == asked.vacancies().size();
        return new ModelCorrection(
                reply.answer(),
                String.join("\n", open.problems(MISSING)),
                nothingKept ? null : "the vacancies " + open.ids());
    }

    private static Batch onlyOpen(Batch batch, OpenVacancies<RatingSubmission> open) {
        List<String> ids = open.ids();
        return new Batch(
                batch.id(),
                batch.stage(),
                batch.leasedUntil(),
                batch.criteria(),
                batch.vacancies().stream()
                        .filter(vacancy -> ids.contains(StageBatches.idOf(vacancy)))
                        .toList(),
                batch.companies(),
                batch.places(),
                batch.located());
    }

    /**
     * Writes the briefs the companies of these ratings need, once per company and batch.
     *
     * @param briefed the companies a brief was tried for; those tried here are added
     * @return the batch with its companies read again, to rate once more, when a brief found a recent red flag and
     *     the run may make another call; {@code null} otherwise
     */
    private @Nullable Batch flaggedByBriefs(Batch batch, List<RatingSubmission> ratings, Set<String> briefed) {
        Optional<Batch> flagged = followUps.briefs().write(batch, ratings, briefed);
        return flagged.isPresent() && meter.beforeCall().isEmpty() ? flagged.get() : null;
    }

    /**
     * One call to the model, its usage recorded.
     *
     * @return {@code null} when the batch alone was too large for the provider: the run gave up on its vacancy; or
     *     when the call was given up while waiting to retry: the batch is put back. A rating kept for want of a quote
     *     is stored before either
     */
    private @Nullable RatingReply ask(
            ModelTarget model,
            Batch batch,
            List<ModelCorrection> corrections,
            OpenVacancies<RatingSubmission> open,
            BatchCalls journal) {
        journal.asking(corrections, open.ids());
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
            journal.replied(reply.usage(), reply.stopReason(), reply.answer(), meter.used(target, reply.usage()));
            return corrections.size() < BuiltInFilter.CORRECTIONS ? reply : takingTrimmed(reply, open.ids());
        } catch (ProviderException e) {
            journal.failed(e.failure());
            if (e.failure() == ProviderFailure.CANCELLED) {
                putBack(batch, open);
                return null;
            }
            if (e.failure() != ProviderFailure.TOO_LARGE || batch.vacancies().size() != 1) {
                throw e;
            }
            open.storeKept();
            if (!open.none()) {
                batches.refuse(
                        batch,
                        StageBatches.idOf(batch.vacancies().getFirst()),
                        "The provider refused the request as too large");
            }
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
}
