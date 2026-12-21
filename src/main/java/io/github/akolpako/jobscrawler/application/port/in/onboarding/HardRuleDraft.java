package io.github.akolpako.jobscrawler.application.port.in.onboarding;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A hard rule as given.
 *
 * @param key     {@code null} to make one of the label
 * @param fail    {@code null} when the rule only marks
 * @param unclear {@code null} when the rule never marks
 * @param pass    {@code null} when the rule gives none
 * @param countries ISO codes of the countries the rule allows places in; empty when the rule names none
 */
public record HardRuleDraft(
        @Nullable String key,
        String label,
        @Nullable String fail,
        @Nullable String unclear,
        @Nullable String pass,
        List<String> countries) {

    public HardRuleDraft {
        Objects.requireNonNull(label, "label");
        countries = List.copyOf(countries);
    }
}
