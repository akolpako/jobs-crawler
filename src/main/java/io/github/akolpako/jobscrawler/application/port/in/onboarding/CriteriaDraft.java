package io.github.akolpako.jobscrawler.application.port.in.onboarding;

import java.util.List;
import java.util.Objects;

/** The criteria as given, before the rules of the domain check them. */
public record CriteriaDraft(List<HardRuleDraft> hardRules, List<RuleDraft> plus, List<RuleDraft> minus, String notes) {

    public CriteriaDraft {
        hardRules = List.copyOf(hardRules);
        plus = List.copyOf(plus);
        minus = List.copyOf(minus);
        Objects.requireNonNull(notes, "notes");
    }
}
