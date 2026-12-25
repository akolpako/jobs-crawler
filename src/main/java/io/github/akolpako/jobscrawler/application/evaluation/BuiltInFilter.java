package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.evaluation.calls.BatchCalls;
import io.github.akolpako.jobscrawler.application.evaluation.calls.ModelCallRecorder;
import io.github.akolpako.jobscrawler.application.model.RunMeter;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluateUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.GuidePart;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Submitted;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.UnknownBatchException;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.InvalidPart;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.PlacesOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RejectionCheckCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RejectionCheckReply;
import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.CostProfile;
import io.github.akolpako.jobscrawler.domain.run.BuiltInCounters;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The step of the hard rules and places of one run: a call per batch, its answer submitted as the
 * agent's would be, except that a rejection is stored only after a check by the model of that task ({@link RejectionCheck}).
 * Every other verdict the server takes is stored at once; only the vacancies and places still open go back
 * to the model with what is wrong, at most {@value #CORRECTIONS} times. Then the run gives up, each with its own
 * reason, on the vacancies still without a verdict. A vacancy given up on goes back to the queue at once, so no lease
 * of the run runs out, and the run passes it over from then on; so does a place without an answer or with one the
 * server refused: it waits for the next run. Every batch the run drops is put back the same way, and so is a batch
 * still unsettled after {@link StageBatches#BATCH_TIME}.
 */
final class BuiltInFilter {

    private static final Logger log = LoggerFactory.getLogger(BuiltInFilter.class);

    /** The most vacancies of one call. */
    static final int BATCH = 10;

    /** How many times an answer goes back to the model before the run gives up on what is still refused. */
    static final int CORRECTIONS = 2;

    /** How many times the rejections of one answer are put to the model: the check and one correction of it. */
    static final int CHECKS = 2;

    private static final String MISSING = "Give one verdict for every vacancy of the batch; missing: ";

    private final RunMeter meter;
    private final BuiltInSteps steps;
    private final ModelTarget target;
    private final @Nullable ModelTarget checking;
    private final StageBatches batches;
    private final PassedInRun passedInRun;
    private final ModelCallRecorder calls;

    /**
     * @param target   the model of the hard rules
     * @param checking the model its rejections are put to once more; {@code null} to store them as the filter gave them
     */
    BuiltInFilter(
            RunMeter meter, BuiltInSteps steps, ModelTarget target, @Nullable ModelTarget checking, StepScope scope) {
        this.meter = meter;
        this.steps = steps;
        this.target = target;
        this.checking = checking;
        this.passedInRun = scope.passed();
        this.calls = scope.calls();
        this.batches = new StageBatches(
                EvaluationStage.FILTER,
                meter,
                steps.waiting().evaluation(),
                new StageModel(target.ref(), CostProfile::filter),
                scope.excluded());
    }

    /**
     * Filters batch after batch.
     *
     * @return why the run must end; empty when nothing is left to filter
     * @throws TaskFailure when the provider gave no answer; the batch is put back first
     */
    Optional<StopReason> run() {
        while (true) {
            Optional<StopReason> stop = batches.beforeBatch();
            if (stop.isPresent()) {
                return stop;
            }
            Optional<Batch> next = batches.next(BATCH);
            if (next.isEmpty()) {
                return batches.whyNone();
            }
            Optional<StopReason> ended = filter(next.get());
            if (ended.isPresent()) {
                return ended;
            }
        }
    }

    /** Asks the model and stores what is right in its answer, asking again for the rest. */
    private Optional<StopReason> filter(Batch batch) {
        List<ModelCorrection> corrections = new ArrayList<>();
        OpenPlaces places = new OpenPlaces(batch);
        OpenVacancies<FilterSubmission> open = new OpenVacancies<>(
                batches,
                batch,
                FilterSubmission::vacancyId,
                verdicts -> count(
                        evaluate().submitFilter(batch.id(), verdicts, List.of(), places.given(), Actor.BUILT_IN)));
        Instant deadline = batches.deadline();
        CallCancel cancel = batches.cancel(deadline);
        Round round = new Round(
                batch,
                target.withCancel(cancel),
                checking == null ? null : checking.withCancel(cancel),
                deadline,
                calls.batch(EvaluationStage.FILTER, batch.id(), target));
        while (true) {
            Optional<PutBack> stopped = stopped(round);
            if (stopped.isPresent()) {
                return stopped.get().stop();
            }
            round.journal().asking(corrections, open.ids());
            FilterReply reply = ask(
                    AiTask.HARD_RULES,
                    round.asked(),
                    batch,
                    round.journal(),
                    () -> steps.model()
                            .filter(new FilterCall(
                                    round.asked(),
                                    steps.guides().guide(EvaluationStage.FILTER),
                                    steps.language(),
                                    batch,
                                    corrections)));
            if (reply == null) {
                return Optional.empty();
            }
            Optional<PutBack> putBack = take(round, reply, open, places);
            if (putBack.isPresent()) {
                return putBack.get().stop();
            }
            if (open.gone() || open.none() && places.wrong().isEmpty()) {
                return Optional.empty();
            }
            if (corrections.size() == CORRECTIONS) {
                giveUp(batch, open, places);
                return Optional.empty();
            }
            corrections.add(correction(batch, reply, open, places));
        }
    }

    /** Puts the batch back when the run must end or the time of the batch is over; empty when a call may be made. */
    private Optional<PutBack> stopped(Round round) {
        Optional<StopReason> stop = meter.beforeCall();
        if (stop.isEmpty() && !batches.overdue(round.deadline())) {
            return Optional.empty();
        }
        batches.release(round.batch());
        return Optional.of(new PutBack(stop.orElse(null)));
    }

    /**
     * One call to the model, its usage recorded.
     *
     * @return {@code null} when the batch alone was too large for the provider: the run gave up on its vacancy; or
     *     when the call was given up while waiting to retry: the batch is put back
     */
    private <R extends ModelReply> @Nullable R ask(
            AiTask task, ModelTarget asked, Batch batch, BatchCalls journal, Supplier<R> call) {
        try {
            R reply = call.get();
            journal.replied(reply.usage(), reply.stopReason(), reply.answer(), meter.used(asked, reply.usage()));
            return reply;
        } catch (ProviderException e) {
            journal.failed(e.failure());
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
            throw new TaskFailure(task, asked.provider(), asked.model(), e);
        }
    }

    /**
     * Stores what the server takes of the answer: the places first, since the last verdict frees those unanswered,
     * then the passes, and the rejections once they are checked.
     *
     * @return empty when the batch goes on; otherwise it was given back during the check
     */
    private Optional<PutBack> take(
            Round round, FilterReply reply, OpenVacancies<FilterSubmission> open, OpenPlaces places) {
        Batch batch = round.batch();
        return switch (reply) {
            case FilterReply.Malformed malformed -> {
                open.malformed(malformed.problem());
                places.malformed(batch, malformed.problem());
                round.journal().taken(openIds -> outcome(reply, openIds, open, places));
                yield Optional.empty();
            }
            case FilterReply.Answered answered -> {
                places.take(answered);
                submitPlaces(batch, places.ofBatch(answered), places);
                RejectionCheck check = new RejectionCheck(batch, open.onOpen(answered.verdicts()));
                open.take(check.withoutRejections(answered.verdicts()), answered.invalid());
                yield storeChecked(round, answered, check, open, places);
            }
        };
    }

    /** Checks the rejections and stores what is left of them; the filter's call is journaled whatever comes of it. */
    private Optional<PutBack> storeChecked(
            Round round,
            FilterReply.Answered answered,
            RejectionCheck check,
            OpenVacancies<FilterSubmission> open,
            OpenPlaces places) {
        List<String> unstored = check.vacancyIds();
        ModelTarget checking = round.checking();
        try {
            Optional<PutBack> putBack =
                    checking == null || open.gone() ? Optional.empty() : check(round, checking, check);
            if (putBack.isEmpty()) {
                open.store(check.verdicts());
                unstored = List.of();
            }
            return putBack;
        } finally {
            List<String> unchecked = unstored;
            round.journal()
                    .taken(openIds -> outcome(answered, openIds, open, places).withoutMissing(unchecked));
        }
    }

    /**
     * Puts the claims to the model, and once more those it gave no usable answer on.
     *
     * @return empty when the check is over; otherwise the batch was given back meanwhile
     */
    private Optional<PutBack> check(Round round, ModelTarget checking, RejectionCheck check) {
        BatchCalls journal = round.journal().rejectionCheck(checking);
        List<ModelCorrection> corrections = new ArrayList<>();
        for (int call = 1; call <= CHECKS && !check.settled(); call++) {
            Optional<PutBack> stopped = stopped(round);
            if (stopped.isPresent()) {
                return stopped;
            }
            journal.asking(corrections, check.openVacancies());
            RejectionCheckReply reply = ask(
                    AiTask.REJECTION_CHECK,
                    checking,
                    round.batch(),
                    journal,
                    () -> steps.model()
                            .checkRejections(new RejectionCheckCall(
                                    checking,
                                    steps.guides().part(GuidePart.FILTER_CHECK),
                                    round.batch(),
                                    check.claims(),
                                    corrections)));
            if (reply == null) {
                return Optional.of(PutBack.GO_ON);
            }
            check.take(reply);
            journal.checked(asked -> check.outcome(asked, reply));
            if (!check.settled()) {
                corrections.add(check.correction(reply));
            }
        }
        return Optional.empty();
    }

    private static CallOutcome outcome(
            FilterReply reply, List<String> asked, OpenVacancies<FilterSubmission> open, OpenPlaces places) {
        int returned = switch (reply) {
            case FilterReply.Malformed malformed -> 0;
            case FilterReply.Answered answered ->
                answered.verdicts().size() + answered.invalid().size() + answered.unnamed();
        };
        return open.outcome(asked, returned).withPlaces(places.outcome(reply));
    }

    /** Submits the answers on places; those the server refuses are open again. */
    private void submitPlaces(Batch batch, List<SpellingAnswer> answers, OpenPlaces places) {
        if (places.given().isEmpty()) {
            return;
        }
        try {
            Submitted submitted =
                    evaluate().submitFilter(batch.id(), List.of(), answers, places.given(), Actor.BUILT_IN);
            count(submitted);
            places.submitted(submitted.places());
        } catch (UnknownBatchException e) {
            log.debug("The batch {} is gone before its places were stored", batch.id());
        }
    }

    private static ModelCorrection correction(
            Batch batch, FilterReply reply, OpenVacancies<FilterSubmission> open, OpenPlaces places) {
        List<String> problems = new ArrayList<>(open.problems(MISSING));
        List<String> only = new ArrayList<>();
        if (!open.none()) {
            only.add("the vacancies " + open.ids());
        }
        if (!places.wrong().isEmpty()) {
            places.wrong().values().stream()
                    .filter(line -> !problems.contains(line))
                    .distinct()
                    .forEach(problems::add);
            only.add("the places " + places.wrong().keySet());
        }
        boolean nothingKept =
                !open.none() && open.ids().size() == batch.vacancies().size();
        return new ModelCorrection(
                reply.answer(), String.join("\n", problems), nothingKept ? null : String.join(" and ", only));
    }

    /**
     * Refuses the vacancies still open and frees the spellings without an answer the server took, so that none waits
     * for the lease of the batch to run out; the run passes those over from then on, or they would be its next batch
     * again.
     */
    private void giveUp(Batch batch, OpenVacancies<FilterSubmission> open, OpenPlaces places) {
        open.giveUp();
        batches.giveUpPlaces(batch, places.wrong().keySet());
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

    private EvaluateUseCase evaluate() {
        return batches.evaluation();
    }

    /** What every call on one batch shares. */
    private record Round(
            Batch batch, ModelTarget asked, @Nullable ModelTarget checking, Instant deadline, BatchCalls journal) {}

    /**
     * The batch is no longer the run's, though vacancies of it are open.
     *
     * @param reason why the run must end; {@code null} when it goes on with the next batch
     */
    private record PutBack(@Nullable StopReason reason) {

        static final PutBack GO_ON = new PutBack(null);

        Optional<StopReason> stop() {
            return Optional.ofNullable(reason);
        }
    }

    /** What the answers of a batch said about its places so far. */
    private static final class OpenPlaces {

        private final String batchId;
        private final Set<String> keys;
        private final Set<String> given = new HashSet<>();
        private final Set<String> settled = new HashSet<>();
        private final Map<String, String> wrong = new LinkedHashMap<>();

        OpenPlaces(Batch batch) {
            this.batchId = batch.id();
            this.keys = batch.places().spellings().stream()
                    .map(task -> task.spelling().key())
                    .collect(Collectors.toUnmodifiableSet());
        }

        /**
         * Takes the answers on the places of the batch. An answer under a key that names no place of the batch is an
         * error of the answer: it is logged, and every place of the batch still without an answer is asked for again,
         * with that key named. The batch holds on to those places meanwhile.
         */
        void take(FilterReply.Answered answered) {
            answered.invalidPlaces().stream()
                    .filter(part -> keys.contains(part.id()) && !settled.contains(part.id()))
                    .forEach(part -> {
                        given.add(part.id());
                        wrong.put(part.id(), part.problem());
                    });
            ofBatch(answered).forEach(answer -> {
                given.add(answer.key());
                wrong.remove(answer.key());
            });
            List<String> foreign = foreign(answered);
            if (!foreign.isEmpty()) {
                log.warn(
                        "The answer of the model on batch {} names places under {}, which are not places of the batch",
                        batchId,
                        foreign);
            }
            keys.stream().filter(key -> !given.contains(key)).sorted().forEach(key -> {
                given.add(key);
                wrong.put(key, unanswered(key, foreign));
            });
        }

        /**
         * Takes what the server made of the answers. A place it refused is wrong and is asked for again; one it
         * stored, or the batch no longer holds, is settled, whatever a later answer says of it.
         */
        void submitted(List<SpellingOutcome> outcomes) {
            Map<String, String> reasons = new LinkedHashMap<>();
            for (SpellingOutcome outcome : outcomes) {
                String key = outcome.key();
                switch (outcome) {
                    case SpellingOutcome.Marked _, SpellingOutcome.NotHeld _, SpellingOutcome.AlreadyAnswered _ ->
                        settled.add(key);
                    case SpellingOutcome.Refused refused -> {
                        if (!settled.contains(key)) {
                            reasons.putIfAbsent(key, refused.reason());
                        }
                    }
                }
            }
            if (reasons.isEmpty()) {
                return;
            }
            reasons.forEach((key, reason) -> wrong.putIfAbsent(key, "Place " + key + ": " + reason));
            log.warn("The server refused places of the model's answer on batch {}: {}", batchId, reasons);
        }

        /** The answers on places of the batch; one under any other key is not taken. */
        List<SpellingAnswer> ofBatch(FilterReply.Answered answered) {
            return answered.places().stream()
                    .filter(answer -> keys.contains(answer.key()))
                    .toList();
        }

        private List<String> foreign(FilterReply.Answered answered) {
            return Stream.concat(
                            answered.places().stream().map(SpellingAnswer::key),
                            answered.invalidPlaces().stream().map(InvalidPart::id))
                    .filter(key -> !keys.contains(key))
                    .distinct()
                    .toList();
        }

        private static String unanswered(String key, List<String> foreign) {
            String missing = "Place " + key + ": no answer under its key from places[].key";
            return foreign.isEmpty()
                    ? missing
                    : missing + "; the answers under " + foreign + " are not places of this batch";
        }

        /** An answer that cannot be read leaves every place open in a batch that has nothing else. */
        void malformed(Batch batch, String problem) {
            if (batch.vacancies().isEmpty()) {
                keys.stream()
                        .filter(key -> !given.contains(key) || wrong.containsKey(key))
                        .forEach(key -> wrong.put(key, problem));
            }
        }

        /** Keys of the spellings answered, rightly or not: the batch holds on to them when its last vacancy is done. */
        Set<String> given() {
            return Set.copyOf(given);
        }

        /** What the answers so far made of the places, read right after the last one was taken. */
        PlacesOutcome outcome(FilterReply reply) {
            int answered =
                    reply instanceof FilterReply.Answered given ? ofBatch(given).size() : 0;
            List<InvalidPart> left = wrong.entrySet().stream()
                    .map(entry -> new InvalidPart(entry.getKey(), entry.getValue()))
                    .toList();
            return new PlacesOutcome(keys.size(), answered, left);
        }

        /** What is wrong with the last answer on a spelling, by its key. */
        Map<String, String> wrong() {
            return wrong;
        }
    }
}
