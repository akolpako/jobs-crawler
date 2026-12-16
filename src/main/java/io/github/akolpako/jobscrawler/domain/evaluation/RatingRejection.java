package io.github.akolpako.jobscrawler.domain.evaluation;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import org.jspecify.annotations.Nullable;

/**
 * The rating's finding that a vacancy that passed the filter stage fails a hard filter after all.
 *
 * @param criterion the key of the hard filter that fails
 * @param quote     the phrase of the vacancy that shows it, word for word: from the text, the role, the city or the
 *                  company name
 * @param found     what the vacancy shows for the rule in a few words, as a {@link Finding}'s; {@code null} when the
 *                  rater gave none
 */
public record RatingRejection(
        String criterion, String quote, @Nullable String found) {

    /** @throws InvalidValueException when {@code found} is blank or too long ({@link Finding#ACCEPTED_LENGTH}) */
    public RatingRejection {
        Texts.requireNonBlank(criterion, "criterion");
        Texts.requireNonBlank(quote, "quote");
        found = RuleBreach.checkedFound(criterion, found);
    }

    /** A rejection without the rater's words for what the vacancy shows. */
    public RatingRejection(String criterion, String quote) {
        this(criterion, quote, null);
    }

    /** The breach this rejection stores. */
    public RuleBreach breach() {
        return new RuleBreach(criterion, quote, found);
    }
}
