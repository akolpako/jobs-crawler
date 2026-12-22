package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import java.util.List;
import java.util.Objects;

/**
 * What the server made of the answer of one call.
 *
 * @param asked    the vacancies still open when the call was made
 * @param returned how many parts on vacancies the answer held, those not in shape included
 * @param accepted the vacancies the server stored from this answer
 * @param errors   the vacancies not taken and why
 * @param missing  the vacancies the answer gave nothing on
 * @param foreign  the vacancies the answer named that are not of the batch
 */
public record CallOutcome(
        List<String> asked,
        int returned,
        List<String> accepted,
        List<CallError> errors,
        List<String> missing,
        List<String> foreign,
        PlacesOutcome places) {

    public CallOutcome {
        asked = List.copyOf(asked);
        if (returned < 0) {
            throw new IllegalArgumentException("negative count of parts");
        }
        accepted = List.copyOf(accepted);
        errors = List.copyOf(errors);
        missing = List.copyOf(missing);
        foreign = List.copyOf(foreign);
        Objects.requireNonNull(places, "places");
    }

    /** A call that brought no answer. */
    public static CallOutcome unanswered(List<String> asked) {
        return new CallOutcome(asked, 0, List.of(), List.of(), List.of(), List.of(), PlacesOutcome.NONE);
    }

    /** Whether the server left anything of the answer untaken, so the answer is worth keeping. */
    public boolean refusedAny() {
        return !errors.isEmpty()
                || !missing.isEmpty()
                || !foreign.isEmpty()
                || !places.wrong().isEmpty();
    }

    public CallOutcome withPlaces(PlacesOutcome answered) {
        return new CallOutcome(asked, returned, accepted, errors, missing, foreign, answered);
    }

    /** The same without {@code unstored} among the missing: the answer gave something on them, but it was not used. */
    public CallOutcome withoutMissing(List<String> unstored) {
        List<String> left =
                missing.stream().filter(id -> !unstored.contains(id)).toList();
        return new CallOutcome(asked, returned, accepted, errors, left, foreign, places);
    }
}
