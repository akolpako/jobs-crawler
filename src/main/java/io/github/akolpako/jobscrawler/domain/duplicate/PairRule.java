package io.github.akolpako.jobscrawler.domain.duplicate;

/** The row of the rules that gave a verdict, or why there is none; with the signals it tells the decision in words. */
public enum PairRule {
    /** The same reference number, no veto, places that allow a merge. */
    STRONG_REFERENCE,
    /** Enough text, contained from the threshold, lengths not too apart, titles alike, no veto, places close. */
    STRONG_TEXT,
    /** Not strong, the text contained from {@link DuplicateRules#SIMILAR_CONTAINMENT}. */
    SIMILAR_TEXT,
    /**
     * Not strong, the same title in places that are not apart: another language may say the same, or one site holds
     * one vacancy twice, rewritten.
     */
    SIMILAR_TITLE,
    /** On one site, the text contained from the threshold, both listed, the places apart: two positions. */
    PARALLEL_PLACE,
    /** On one site, the text contained from the threshold, both listed, a veto: another level or number. */
    PARALLEL_VETO,
    /** Nothing: the text not alike enough, or the titles apart. */
    NONE_BELOW,
    /** Nothing: a text too short to be a signal, and no reference number in common. */
    NONE_SHORT_TEXT,
    /** Nothing, though the number or the text was strong: the places do not allow a merge. */
    NONE_PLACE,
    /** Nothing, though the number or the text was strong: another level or number. */
    NONE_VETO
}
