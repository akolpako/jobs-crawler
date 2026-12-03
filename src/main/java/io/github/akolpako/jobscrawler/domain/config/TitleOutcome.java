package io.github.akolpako.jobscrawler.domain.config;

import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import org.jspecify.annotations.Nullable;

/** How a vacancy whose title passed got on afterwards, as the audit of the title rules counts it. */
public enum TitleOutcome {
    /** Rated in the green band. */
    GREEN,
    /** Rated in the yellow band. */
    YELLOW,
    /** Rated in the red band. */
    RED,
    /** Filtered out by a hard rule of the criteria, by the filter stage or by the rating. */
    FILTERED,
    /**
     * Neither rated in a band nor filtered by a hard rule: waiting, closed before that, of a blocked company, or rated
     * in a group of an older server.
     */
    UNRATED;

    /**
     * @param ratingGroup the group of the vacancy's rating; {@code null} when it is not rated
     * @param filter      the outcome of its hard rules; {@code null} until they ran
     */
    public static TitleOutcome of(@Nullable String ratingGroup, @Nullable FilterResult filter) {
        if (ratingGroup != null) {
            return Band.byKey(ratingGroup).map(TitleOutcome::of).orElse(UNRATED);
        }
        if (filter != null && filter.verdict() == FilterResult.Verdict.REJECT && !filter.companyBlocked()) {
            return FILTERED;
        }
        return UNRATED;
    }

    private static TitleOutcome of(Band band) {
        return switch (band) {
            case GREEN -> GREEN;
            case YELLOW -> YELLOW;
            case RED -> RED;
        };
    }
}
