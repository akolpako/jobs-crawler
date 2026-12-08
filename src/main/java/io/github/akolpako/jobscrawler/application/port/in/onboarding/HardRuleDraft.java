package io.github.akolpako.jobscrawler.application.port.in.onboarding;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A hard rule as given.
 *
 * @param key     {@code null} to make one of the label
 * @param fail    {@code null} when the rule only marks
 * @param unclear {@code null} when the rule never marks
 * @param pass    {@code null} when the rule gives none
 */
public record HardRuleDraft(
        @Nullable String key,
        String label,
        @Nullable String fail,
        @Nullable String unclear,
        @Nullable String pass) {

    public HardRuleDraft {
        Objects.requireNonNull(label, "label");
    }
}
