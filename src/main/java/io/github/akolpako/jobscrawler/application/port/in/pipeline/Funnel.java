package io.github.akolpako.jobscrawler.application.port.in.pipeline;

import java.util.List;
import java.util.Objects;

/**
 * Every vacancy ever stored and where it is now, for the funnel of the Digest. A vacancy is in exactly one place: in
 * one branch of the step where it left the way to an application, or in the last step. The count of a step is the
 * count of the one before it less that step's branches, so the first step is every vacancy and the last one those
 * applied for.
 *
 * @param steps found, fully loaded, rated, shortlisted and applied, in this order
 */
public record Funnel(List<Step> steps) {

    public Funnel {
        steps = List.copyOf(steps);
    }

    /** A step every vacancy in it reached, and the branches that left the way there. */
    public record Step(StepKey key, int count, List<Branch> branches) {

        public Step {
            Objects.requireNonNull(key, "key");
            branches = List.copyOf(branches);
        }
    }

    /** Vacancies that stopped at a step; a branch with no vacancy in it has the count 0. */
    public record Branch(BranchKey key, int count) {

        public Branch {
            Objects.requireNonNull(key, "key");
        }
    }

    public enum StepKey {
        FOUND,
        LOADED,
        RATED,
        SHORTLISTED,
        APPLIED
    }

    /**
     * Where vacancies stopped, in the order a step lists them; {@link #waiting()} says whether they are still on their
     * way.
     */
    public enum BranchKey {
        /** Found, the text not loaded yet. */
        PENDING(true),
        /** Rejected by the title rules. */
        TITLE_REJECTED(false),
        /** Filtered out because the user blocked the company. */
        COMPANY_BLOCKED(false),
        /** Rejected by a hard rule on the card, before the text was downloaded. */
        CARD_FILTERED(false),
        /** Merged into an earlier vacancy. */
        MERGED(false),
        /** Filtered out by a hard rule. */
        FILTERED(false),
        /** Loaded, waiting for the hard rules or the rating. */
        TO_EVALUATE(true),
        /** Rated, waiting for the user in a band of Review. */
        NEW(true),
        /** Rated, on the watch list of Review. */
        WATCHED(true),
        /** Shortlisted, the application not sent yet. */
        TO_APPLY(true),
        /** Rejected by the user at the step of the branch. */
        REJECTED(false),
        /** Closed by the employer at the step of the branch. */
        CLOSED(false),
        /** Closed because no search showed it while it waited for its text. */
        UNSEEN(false);

        private final boolean waiting;

        BranchKey(boolean waiting) {
            this.waiting = waiting;
        }

        public boolean waiting() {
            return waiting;
        }
    }
}
