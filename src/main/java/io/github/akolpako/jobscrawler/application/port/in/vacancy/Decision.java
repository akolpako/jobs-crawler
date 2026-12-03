package io.github.akolpako.jobscrawler.application.port.in.vacancy;

import java.util.Objects;

/** A change of a vacancy's status the user decides, in the UI or through the agent. */
public sealed interface Decision {

    /** {@code new} to {@code shortlisted}: the user wants to apply. */
    record Shortlist() implements Decision {}

    /**
     * {@code new}, {@code shortlisted}, {@code preparing} or {@code prepared} to {@code rejected}.
     *
     * @param reason the key of one of {@link DecideUseCase#rejectReasons()}
     */
    record Reject(String reason) implements Decision {

        public Reject {
            Objects.requireNonNull(reason, "reason");
        }
    }

    /**
     * {@code shortlisted}, {@code preparing} or {@code prepared} to {@code applied}; records the application, sent
     * today, with the note and files of the preparation.
     */
    record Applied() implements Decision {}

    /**
     * {@code shortlisted}, or {@code rejected} before the application was prepared, back to {@code new}: the user takes
     * the decision back and the vacancy waits in Review again.
     */
    record BackToReview() implements Decision {}

    /** {@code filtered} back to {@code fetched}, for the hard filters to look again. */
    record ReturnToQueue() implements Decision {}
}
