package io.github.akolpako.jobscrawler.domain.evaluation;

import io.github.akolpako.jobscrawler.domain.shared.Texts;

/**
 * The rating's finding that a vacancy that passed the filter stage fails a hard filter after all.
 *
 * @param criterion the key of the hard filter that fails
 * @param quote     the phrase of the vacancy that shows it, word for word: from the text, the role, the city or the
 *                  company name
 */
public record RatingRejection(String criterion, String quote) {

    public RatingRejection {
        Texts.requireNonBlank(criterion, "criterion");
        Texts.requireNonBlank(quote, "quote");
    }
}
