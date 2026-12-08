package io.github.akolpako.jobscrawler.application.port.in.onboarding;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A plus or a minus as given.
 *
 * @param label {@code null} when the start of the text serves
 */
public record RuleDraft(
        int n, String text, int weight, @Nullable String label) {

    public RuleDraft {
        Objects.requireNonNull(text, "text");
    }
}
