package io.github.akolpako.jobscrawler.domain.duplicate;

import io.github.akolpako.jobscrawler.domain.place.PlaceRelation;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Decides what a vacancy whose text just came is to an earlier one of its company. A merge needs strong evidence,
 * a doubt gives a visible link: a link too many costs the user a click, a wrong merge is not seen.
 *
 * <ul>
 *   <li><b>Strong:</b> no veto, places that allow a merge ({@link PlaceRelation#allowsMerge()}), and the same
 *       reference number or an alike text: enough words, contained from the threshold, a ratio of lengths from
 *       {@value #MIN_LENGTH_RATIO}, titles the same or compatible. On another site the earlier one not closed is
 *       the same vacancy, merged; closed, a repost. On the same site the earlier one listed is a parallel vacancy;
 *       not listed, a repost, hidden when the user rejected the earlier one.</li>
 *   <li><b>Similar:</b> not strong, and the text contained from {@value #SIMILAR_CONTAINMENT} or the same title in
 *       places not apart. On another site doubtful; on the same site parallel when the text is contained from the
 *       threshold and the earlier one listed, one text for two cities or two levels; otherwise doubtful when the
 *       title is the same in places not apart and nothing vetoes, a site may hold one vacancy twice, rewritten;
 *       otherwise nothing.</li>
 * </ul>
 *
 * <p>Only time tells a repost from a vacancy hired twice; the text does not.
 */
public final class DuplicateRules {

    /** A shorter text that a long page holds whole is not the same vacancy. */
    public static final double MIN_LENGTH_RATIO = 0.5;

    /** The containment from which a pair is shown as similar. */
    public static final double SIMILAR_CONTAINMENT = 0.6;

    private final double threshold;

    /** @param threshold the containment from which an alike text makes a strong pair; above 0, at most 1 */
    public DuplicateRules(double threshold) {
        if (!(threshold > 0 && threshold <= 1)) {
            throw new IllegalArgumentException("threshold must be above 0 and at most 1, not " + threshold);
        }
        this.threshold = threshold;
    }

    public PairDecision decide(PairSignals signals, CandidateStanding standing) {
        if (strong(signals)) {
            PairRule rule =
                    signals.reference() == ReferenceMatch.SAME ? PairRule.STRONG_REFERENCE : PairRule.STRONG_TEXT;
            return new PairDecision(strongVerdict(standing), rule, signals);
        }
        if (similar(signals)) {
            return similarDecision(signals, standing);
        }
        return none(signals);
    }

    /**
     * The candidate with the strongest decision ({@link PairDecision#STRONGEST_FIRST}), not the one with the most
     * alike text: one text posted for Zürich and Bern may contain a copy of the Zürich one a little more in Bern.
     * Of candidates alike in every way the first given wins.
     *
     * @return empty when there is no candidate
     */
    public Optional<DuplicateChoice> choose(List<DuplicateCandidate> candidates) {
        return candidates.stream()
                .map(candidate -> new DuplicateChoice(candidate, decide(candidate.signals(), candidate.standing())))
                .min(Comparator.comparing(DuplicateChoice::decision, PairDecision.STRONGEST_FIRST));
    }

    private boolean strong(PairSignals signals) {
        return !signals.veto()
                && signals.place().allowsMerge()
                && (signals.reference() == ReferenceMatch.SAME || alikeText(signals));
    }

    private boolean alikeText(PairSignals signals) {
        TextOverlap text = signals.text();
        return containedFromThreshold(text)
                && text.lengthRatio() >= MIN_LENGTH_RATIO
                && signals.title() != TitleMatch.DIFFERENT;
    }

    private static PairVerdict strongVerdict(CandidateStanding standing) {
        if (!standing.sameSite()) {
            return standing.closed() ? PairVerdict.REPOSTED : PairVerdict.MERGED;
        }
        if (standing.listed()) {
            return PairVerdict.PARALLEL;
        }
        return standing.rejected() ? PairVerdict.MERGED_HIDDEN : PairVerdict.REPOSTED;
    }

    private static boolean similar(PairSignals signals) {
        return similarText(signals.text()) || similarTitle(signals);
    }

    private static boolean similarText(TextOverlap text) {
        return text.enough() && text.containment() >= SIMILAR_CONTAINMENT;
    }

    private static boolean similarTitle(PairSignals signals) {
        PlaceRelation place = signals.place();
        return signals.title() == TitleMatch.SAME
                && place != PlaceRelation.DIFFERENT
                && place != PlaceRelation.SAME_REGION;
    }

    private PairDecision similarDecision(PairSignals signals, CandidateStanding standing) {
        if (!standing.sameSite()) {
            PairRule rule = similarText(signals.text()) ? PairRule.SIMILAR_TEXT : PairRule.SIMILAR_TITLE;
            return new PairDecision(PairVerdict.DOUBTFUL, rule, signals);
        }
        if (containedFromThreshold(signals.text()) && standing.listed()) {
            return new PairDecision(PairVerdict.PARALLEL, parallelRule(signals), signals);
        }
        if (similarTitle(signals) && !signals.veto()) {
            return new PairDecision(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TITLE, signals);
        }
        return none(signals);
    }

    private static PairRule parallelRule(PairSignals signals) {
        if (signals.veto()) {
            return PairRule.PARALLEL_VETO;
        }
        return signals.place().allowsMerge() ? PairRule.SIMILAR_TEXT : PairRule.PARALLEL_PLACE;
    }

    private PairDecision none(PairSignals signals) {
        return new PairDecision(PairVerdict.NONE, noneRule(signals), signals);
    }

    /** What kept the pair from the strong row: a veto or the places when the evidence was there, else the text. */
    private PairRule noneRule(PairSignals signals) {
        if (signals.reference() == ReferenceMatch.SAME || alikeText(signals)) {
            return signals.veto() ? PairRule.NONE_VETO : PairRule.NONE_PLACE;
        }
        return signals.text().enough() ? PairRule.NONE_BELOW : PairRule.NONE_SHORT_TEXT;
    }

    private boolean containedFromThreshold(TextOverlap text) {
        return text.enough() && text.containment() >= threshold;
    }
}
