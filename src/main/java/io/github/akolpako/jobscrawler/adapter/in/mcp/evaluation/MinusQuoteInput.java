package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.akolpako.jobscrawler.domain.evaluation.MinusQuote;
import java.util.Objects;

/**
 * @param n     the number of a minus in {@code minus}
 * @param quote one short sentence of the text that shows it, character for character; blank when no words of the text do
 */
record MinusQuoteInput(
        @JsonPropertyDescription("The number of a minus given in minus")
        Integer n,

        @JsonPropertyDescription("One short sentence of the text that shows the minus, copied character for "
                + "character; empty when the text does not show it in words")
        String quote) {

    /** Whether it only says that the text shows the minus in no words. */
    boolean isEmpty() {
        return Objects.requireNonNull(quote, "quote").isBlank();
    }

    MinusQuote toDomain() {
        return new MinusQuote(Objects.requireNonNull(n, "n"), Objects.requireNonNull(quote, "quote"));
    }
}
