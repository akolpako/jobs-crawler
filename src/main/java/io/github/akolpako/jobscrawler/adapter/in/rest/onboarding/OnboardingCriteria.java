package io.github.akolpako.jobscrawler.adapter.in.rest.onboarding;

import io.github.akolpako.jobscrawler.application.port.in.onboarding.CriteriaDraft;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** The criteria; a list the body omits is empty. */
record OnboardingCriteria(
        @Nullable List<OnboardingHardRule> hardRules,
        @Nullable List<OnboardingRule> plus,
        @Nullable List<OnboardingRule> minus,
        @Nullable String notes) {

    CriteriaDraft toDraft() {
        return new CriteriaDraft(
                OnboardingRequest.orEmpty(hardRules).stream()
                        .map(OnboardingHardRule::toDraft)
                        .toList(),
                OnboardingRequest.orEmpty(plus).stream()
                        .map(rule -> rule.toDraft("criteria.plus"))
                        .toList(),
                OnboardingRequest.orEmpty(minus).stream()
                        .map(rule -> rule.toDraft("criteria.minus"))
                        .toList(),
                notes == null ? "" : notes);
    }
}
