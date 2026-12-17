package io.github.akolpako.jobscrawler.domain.evaluation;

import java.util.List;
import java.util.Objects;

/**
 * What the check of a card (role, company, city and the facts a site lists, without the text) says about a vacancy:
 * whether its text is worth downloading.
 *
 * @param rules for {@link Answer#REJECT} the hard rules the card shows failing, each with its quote; empty otherwise
 */
public record CardVerdict(Answer answer, List<RuleBreach> rules) {

    public enum Answer {
        /** The card itself shows a hard rule failing: the text is not downloaded. */
        REJECT,
        /** The card hints at a failing rule without showing it: the text waits. */
        LATER,
        /** Everything else: the text is downloaded. */
        DOWNLOAD
    }

    public static final CardVerdict LATER = new CardVerdict(Answer.LATER, List.of());
    public static final CardVerdict DOWNLOAD = new CardVerdict(Answer.DOWNLOAD, List.of());

    public CardVerdict {
        Objects.requireNonNull(answer, "answer");
        rules = List.copyOf(rules);
        if (answer == Answer.REJECT && rules.isEmpty()) {
            throw new IllegalArgumentException("A rejected card names the rules it fails");
        }
        if (answer != Answer.REJECT && !rules.isEmpty()) {
            throw new IllegalArgumentException("Only a rejected card names rules, not " + answer);
        }
    }
}
