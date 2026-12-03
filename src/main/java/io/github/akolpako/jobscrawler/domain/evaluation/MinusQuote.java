package io.github.akolpako.jobscrawler.domain.evaluation;

import io.github.akolpako.jobscrawler.domain.shared.Texts;

/**
 * The words of a vacancy text that show a minus of the criteria: the rating quotes them so the UI can mark
 * them in the text.
 *
 * @param n     the number of the minus
 * @param quote a short passage of the text, word for word
 */
public record MinusQuote(int n, String quote) {

    public MinusQuote {
        Texts.requireNonBlank(quote, "quote");
    }
}
