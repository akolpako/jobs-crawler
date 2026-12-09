package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.duplicate.CandidateStanding;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.PairDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.PairRule;
import io.github.akolpako.jobscrawler.domain.duplicate.PairSignals;
import io.github.akolpako.jobscrawler.domain.duplicate.PairVerdict;
import io.github.akolpako.jobscrawler.domain.duplicate.ReferenceMatch;
import io.github.akolpako.jobscrawler.domain.duplicate.TextOverlap;
import io.github.akolpako.jobscrawler.domain.duplicate.TitleMatch;
import io.github.akolpako.jobscrawler.domain.duplicate.UserVerdict;
import io.github.akolpako.jobscrawler.domain.place.PlaceRelation;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * An entry of the journal of duplicates, flat: {@code runId}, {@code signals} and {@code threshold} only in an entry
 * of the system, whose {@code verdict} and {@code rule} are those of the rules; an entry of the user has the verdict
 * {@code merged}, {@code not_duplicate} or {@code split} and the rule {@code user}. Entries are only inserted, so
 * they carry no version.
 *
 * @param pairKey the smaller id of the pair, a colon and the larger, for the entries of one pair
 */
@Document(DuplicateDecisionDocument.COLLECTION)
public record DuplicateDecisionDocument(
        @Id @Nullable String id,
        Instant at,
        String by,
        @Nullable String runId,
        String vacancyId,
        String otherId,
        String pairKey,
        String verdict,
        String rule,
        @Nullable SignalsDocument signals,
        @Nullable Double threshold) {

    public static final String COLLECTION = "duplicate_decisions";

    private static final String USER_RULE = "user";

    public static DuplicateDecisionDocument from(DuplicateDecision decision) {
        return switch (decision.call()) {
            case DuplicateDecision.Checked checked ->
                new DuplicateDecisionDocument(
                        null,
                        decision.at(),
                        Keys.of(Actor.SYSTEM),
                        checked.runId(),
                        decision.vacancyId(),
                        decision.otherId(),
                        decision.pairKey(),
                        Keys.of(checked.decision().verdict()),
                        Keys.of(checked.decision().rule()),
                        SignalsDocument.from(checked.decision().signals(), checked.standing()),
                        checked.threshold());
            case DuplicateDecision.UserCall user ->
                new DuplicateDecisionDocument(
                        null,
                        decision.at(),
                        Keys.of(user.by()),
                        null,
                        decision.vacancyId(),
                        decision.otherId(),
                        decision.pairKey(),
                        Keys.of(user.verdict()),
                        USER_RULE,
                        null,
                        null);
        };
    }

    public DuplicateDecision toDomain() {
        Actor actor = Keys.parse(Actor.class, by);
        if (actor != Actor.SYSTEM) {
            return DuplicateDecision.byUser(at, vacancyId, otherId, actor, Keys.parse(UserVerdict.class, verdict));
        }
        SignalsDocument stored = Objects.requireNonNull(signals, () -> "Duplicate decision " + id + " has no signals");
        PairDecision decision = new PairDecision(
                Keys.parse(PairVerdict.class, verdict), Keys.parse(PairRule.class, rule), stored.toDomain());
        return new DuplicateDecision(
                at,
                vacancyId,
                otherId,
                new DuplicateDecision.Checked(
                        Objects.requireNonNull(runId, () -> "Duplicate decision " + id + " has no run"),
                        decision,
                        stored.standing(),
                        Objects.requireNonNull(threshold, () -> "Duplicate decision " + id + " has no threshold")));
    }

    /**
     * What the rules read about the pair and where the other vacancy stood.
     *
     * @param words       the compared words of the vacancy and of the other one
     * @param otherListed a posting of the other vacancy on the same site was seen by the search of the run
     * @param otherStatus {@code open}, {@code closed} or {@code rejected}: the status of the other vacancy as the rules
     *                    tell it
     */
    record SignalsDocument(
            double containment,
            double jaccard,
            double lengthRatio,
            List<Integer> words,
            String title,
            boolean levelConflict,
            String place,
            String reference,
            boolean sameSite,
            boolean otherListed,
            String otherStatus) {

        static SignalsDocument from(PairSignals signals, CandidateStanding standing) {
            TextOverlap text = signals.text();
            return new SignalsDocument(
                    text.containment(),
                    text.jaccard(),
                    text.lengthRatio(),
                    List.of(text.words(), text.otherWords()),
                    Keys.of(signals.title()),
                    signals.levelConflict(),
                    Keys.of(signals.place()),
                    Keys.of(signals.reference()),
                    standing.sameSite(),
                    standing.seen(),
                    Keys.of(standing.status()));
        }

        PairSignals toDomain() {
            if (words.size() != 2) {
                throw new IllegalArgumentException("Duplicate decision signals need two word counts, not " + words);
            }
            return new PairSignals(
                    new TextOverlap(containment, lengthRatio, jaccard, words.get(0), words.get(1)),
                    Keys.parse(TitleMatch.class, title),
                    levelConflict,
                    Keys.parse(PlaceRelation.class, place),
                    Keys.parse(ReferenceMatch.class, reference));
        }

        CandidateStanding standing() {
            return new CandidateStanding(
                    sameSite, otherListed, Keys.parse(CandidateStanding.Status.class, otherStatus));
        }
    }
}
