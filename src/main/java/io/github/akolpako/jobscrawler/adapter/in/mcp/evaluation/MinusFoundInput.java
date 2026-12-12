package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.akolpako.jobscrawler.domain.evaluation.Finding;
import java.util.Objects;

/**
 * A type of its own for each side, so the tool's schema describes the number of each side and has no shared
 * definition to refer to.
 *
 * @param n     the number of a minus in {@code minus}
 * @param words what the text shows for it, in up to three words
 */
record MinusFoundInput(
        @JsonPropertyDescription("The number of a minus given in minus")
        Integer n,

        @JsonPropertyDescription("What the text shows for it, in up to three words")
        String words) {

    Finding toDomain() {
        return new Finding(Objects.requireNonNull(n, "n"), Objects.requireNonNull(words, "words"));
    }
}
