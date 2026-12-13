package io.github.akolpako.jobscrawler.domain.evaluation;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A hard rule a vacancy is said to fail, with the phrase that shows it and what it shows in the rater's words.
 *
 * @param criterion the key of the hard rule, or {@link Criteria.HardRule#COMPANY_BLOCKED}
 * @param quote     the phrase of the vacancy; {@code null} for a blocked company and for old verdicts where the agent
 *                  gave none
 * @param found     what the vacancy shows for the rule, such as {@code German required}: the UI names the rule by it;
 *                  {@code null} when the rater gave none, for a blocked company and in old verdicts
 */
public record RuleBreach(
        String criterion, @Nullable String quote, @Nullable String found) {

    public RuleBreach {
        Objects.requireNonNull(criterion, "criterion");
        if (criterion.isBlank()) {
            throw new IllegalArgumentException("A rule breach names its criterion");
        }
    }

    /** A breach without the rater's words for it. */
    public RuleBreach(String criterion, @Nullable String quote) {
        this(criterion, quote, null);
    }

    /**
     * The rater's words for a new breach of {@code criterion}, stripped and bounded as a new {@link Finding}'s are; a
     * stored one is read as it is.
     *
     * @return {@code null} when the rater gave none
     * @throws InvalidValueException when the words are blank or too long
     */
    static @Nullable String checkedFound(String criterion, @Nullable String found) {
        if (found == null) {
            return null;
        }
        String words = found.strip();
        if (words.isEmpty()) {
            throw new InvalidValueException(EvaluationRefusal.RULE_FOUND_BLANK.with(criterion));
        }
        Finding.requireFits(words);
        return words;
    }
}
