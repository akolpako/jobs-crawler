package io.github.akolpako.jobscrawler.domain.duplicate;

import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.Instant;
import java.util.Objects;

/**
 * An entry of the journal of duplicates: why two vacancies were taken for one, two or maybe one. An entry is never
 * changed; a later decision on the pair is a new entry. The journal explains the decisions, it does not make them:
 * the groups and links live in the vacancies.
 *
 * @param vacancyId the vacancy decided on: the one whose text came, or the one the user acted on
 * @param otherId   the other vacancy of the pair; for a merged candidate, the primary of its group
 */
public record DuplicateDecision(Instant at, String vacancyId, String otherId, Call call) {

    public DuplicateDecision {
        Objects.requireNonNull(at, "at");
        Texts.requireNonBlank(vacancyId, "vacancyId");
        Texts.requireNonBlank(otherId, "otherId");
        if (vacancyId.equals(otherId)) {
            throw new IllegalArgumentException("Vacancy " + vacancyId + " is no pair with itself");
        }
        Objects.requireNonNull(call, "call");
    }

    /** The check for duplicates chose {@code choice} for vacancy {@code vacancyId} in run {@code runId}. */
    public static DuplicateDecision checked(
            Instant at, String vacancyId, String runId, DuplicateChoice choice, double threshold) {
        return new DuplicateDecision(
                at,
                vacancyId,
                choice.candidate().vacancyId(),
                new Checked(runId, choice.decision(), choice.candidate().standing(), threshold));
    }

    public static DuplicateDecision byUser(
            Instant at, String vacancyId, String otherId, Actor by, UserVerdict verdict) {
        return new DuplicateDecision(at, vacancyId, otherId, new UserCall(by, verdict));
    }

    /** The same for either order of the two vacancies: the smaller id, a colon, the larger. */
    public String pairKey() {
        return pairKey(vacancyId, otherId);
    }

    /** The key of the pair of two vacancies, see {@link #pairKey()}. */
    public static String pairKey(String one, String other) {
        return one.compareTo(other) < 0 ? one + ":" + other : other + ":" + one;
    }

    /** Whether the user said the two are different vacancies: not a duplicate, or split off the group. */
    public boolean keptApart() {
        return call instanceof UserCall(Actor by, UserVerdict verdict)
                && (verdict == UserVerdict.NOT_DUPLICATE || verdict == UserVerdict.SPLIT);
    }

    public JournalVerdict verdict() {
        return switch (call) {
            case Checked checked -> JournalVerdict.of(checked.decision().verdict());
            case UserCall user -> JournalVerdict.of(user.verdict());
        };
    }

    public Actor by() {
        return switch (call) {
            case Checked checked -> Actor.SYSTEM;
            case UserCall user -> user.by();
        };
    }

    /** Who decided, and on what. */
    public sealed interface Call permits Checked, UserCall {}

    /**
     * The server decided when the text came, by the rules.
     *
     * @param standing  where the other vacancy stood next to this one
     * @param threshold the containment from which the text made a strong pair, {@code dedupThreshold} of the time
     */
    public record Checked(String runId, PairDecision decision, CandidateStanding standing, double threshold)
            implements Call {

        public Checked {
            Texts.requireNonBlank(runId, "runId");
            Objects.requireNonNull(decision, "decision");
            Objects.requireNonNull(standing, "standing");
            if (!(threshold > 0 && threshold <= 1)) {
                throw new IllegalArgumentException("threshold must be above 0 and at most 1, not " + threshold);
            }
        }
    }

    /**
     * The user decided, in the UI or through the agent.
     *
     * @param by {@link Actor#USER} or {@link Actor#AGENT}
     */
    public record UserCall(Actor by, UserVerdict verdict) implements Call {

        public UserCall {
            Objects.requireNonNull(by, "by");
            if (by == Actor.SYSTEM) {
                throw new IllegalArgumentException("A user's call is not made by the system");
            }
            Objects.requireNonNull(verdict, "verdict");
        }
    }
}
