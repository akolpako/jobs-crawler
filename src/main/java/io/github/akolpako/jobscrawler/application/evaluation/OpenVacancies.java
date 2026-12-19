package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaChangedException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.UnknownBatchException;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallError;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallErrorKind;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.InvalidPart;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.PlacesOutcome;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * The vacancies of a batch still without a verdict or rating, and why. What an answer of the model gives in order is
 * stored at once, so nothing it gives later, or fails to give, takes it back; the model is told only about the rest,
 * and a run that gives up refuses each of them with its own reason.
 *
 * @param <S> what the stage submits on one vacancy
 */
final class OpenVacancies<S> {

    private final StageBatches batches;
    private final Batch batch;
    private final Function<S, String> vacancyId;
    private final Consumer<List<S>> submit;
    private final Set<String> batchIds;
    private final Set<String> open;
    private final Map<String, CallError> reasons = new LinkedHashMap<>();
    private final List<String> accepted = new ArrayList<>();
    private final List<String> foreign = new ArrayList<>();
    private final List<S> kept = new ArrayList<>();
    private @Nullable String wholeProblem;
    private boolean gone;

    /** @param submit submits for the batch; what it refuses stays open */
    OpenVacancies(StageBatches batches, Batch batch, Function<S, String> vacancyId, Consumer<List<S>> submit) {
        this.batches = batches;
        this.batch = batch;
        this.vacancyId = vacancyId;
        this.submit = submit;
        this.open = new LinkedHashSet<>(
                batch.vacancies().stream().map(StageBatches::idOf).toList());
        this.batchIds = Set.copyOf(open);
    }

    /** Nothing of the answer could be read. */
    void malformed(String problem) {
        forget();
        wholeProblem = problem;
    }

    /** The parts on vacancies still open, the first of each. */
    List<S> onOpen(List<S> parts) {
        Map<String, S> first = new LinkedHashMap<>();
        for (S part : parts) {
            String id = vacancyId.apply(part);
            if (open.contains(id)) {
                first.putIfAbsent(id, part);
            }
        }
        return List.copyOf(first.values());
    }

    /**
     * Stores every part on an open vacancy the server takes. A part on a vacancy stored before is passed over, and a
     * vacancy stored before may be missing.
     */
    void take(List<S> parts, List<InvalidPart> invalid) {
        forget();
        parts.stream()
                .map(vacancyId)
                .filter(id -> !batchIds.contains(id))
                .distinct()
                .forEach(foreign::add);
        store(parts);
        invalid.stream()
                .filter(part -> open.contains(part.id()))
                .forEach(part -> reasons.putIfAbsent(
                        part.id(), new CallError(part.id(), CallErrorKind.PART_SHAPE, part.problem())));
    }

    /**
     * Stores the parts on open vacancies together, or each alone when the server refuses one of them; nothing when the
     * batch is gone.
     */
    void store(List<S> parts) {
        List<S> given = onOpen(parts);
        if (gone || given.isEmpty()) {
            return;
        }
        try {
            submitted(given);
        } catch (InvalidValueException e) {
            given.forEach(this::storeAlone);
        }
    }

    /** Keeps parts that go back to the model but are good enough to store when it gives no better ones. */
    void keep(List<S> parts) {
        kept.addAll(0, onOpen(parts));
    }

    /** Keeps the parts on vacancies something is kept for in its place; the other parts are passed over. */
    void replaceKept(List<S> parts) {
        Set<String> ids = kept.stream().map(vacancyId).collect(Collectors.toSet());
        keep(parts.stream().filter(part -> ids.contains(vacancyId.apply(part))).toList());
    }

    /** Stores what was kept for the vacancies still open, the latest of each; called before the batch is left. */
    void storeKept() {
        List<S> parts = List.copyOf(kept);
        kept.clear();
        store(parts);
    }

    private void storeAlone(S part) {
        if (gone) {
            return;
        }
        try {
            submitted(List.of(part));
        } catch (InvalidValueException e) {
            String id = vacancyId.apply(part);
            reasons.putIfAbsent(id, new CallError(id, CallErrorKind.SERVER_REFUSED, String.valueOf(e.getMessage())));
        }
    }

    private void submitted(List<S> parts) {
        try {
            submit.accept(parts);
            parts.stream().map(vacancyId).forEach(id -> {
                open.remove(id);
                accepted.add(id);
            });
        } catch (CriteriaChangedException | UnknownBatchException e) {
            gone = true;
        }
    }

    private void forget() {
        reasons.clear();
        accepted.clear();
        foreign.clear();
        wholeProblem = null;
    }

    /** Whether the batch is gone: the criteria changed or the lease ran out, so there is nothing left to do for it. */
    boolean gone() {
        return gone;
    }

    boolean none() {
        return open.isEmpty();
    }

    /** Ids of the vacancies still open, in the order of the batch. */
    List<String> ids() {
        return List.copyOf(open);
    }

    /**
     * What to tell the model of its last answer.
     *
     * @param ask how to ask for the vacancies the answer left out, followed by their ids
     * @return empty when no vacancy is open
     */
    List<String> problems(String ask) {
        if (open.isEmpty()) {
            return List.of();
        }
        String whole = wholeProblem;
        if (whole != null) {
            return List.of(whole);
        }
        List<String> lines = new ArrayList<>(
                reasons.values().stream().map(CallError::problem).toList());
        List<String> missing =
                open.stream().filter(id -> !reasons.containsKey(id)).toList();
        if (!missing.isEmpty()) {
            lines.add(ask + missing);
        }
        if (!foreign.isEmpty()) {
            lines.add("Not vacancies of this batch: " + foreign);
        }
        return lines;
    }

    /** Refuses every vacancy still open; none when the batch is gone. */
    void giveUp() {
        if (gone) {
            return;
        }
        ids().forEach(id -> batches.refuse(batch, id, reasonFor(id)));
    }

    private String reasonFor(String id) {
        String whole = wholeProblem;
        if (whole != null) {
            return whole;
        }
        CallError reason = reasons.get(id);
        return reason != null ? reason.problem() : "Vacancy " + id + ": the answer gave nothing for it";
    }

    /**
     * What the server made of the last answer, read before anything else is stored.
     *
     * @param asked    the vacancies open when the call was made
     * @param returned how many parts on vacancies the answer held
     */
    CallOutcome outcome(List<String> asked, int returned) {
        String whole = wholeProblem;
        List<CallError> errors = whole != null
                ? open.stream()
                        .map(id -> new CallError(id, CallErrorKind.WHOLE_ANSWER, whole))
                        .toList()
                : List.copyOf(reasons.values());
        List<String> missing = whole != null
                ? List.of()
                : open.stream().filter(id -> !reasons.containsKey(id)).toList();
        return new CallOutcome(asked, returned, accepted, errors, missing, foreign, PlacesOutcome.NONE);
    }
}
