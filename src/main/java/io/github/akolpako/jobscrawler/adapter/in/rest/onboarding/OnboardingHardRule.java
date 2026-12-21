package io.github.akolpako.jobscrawler.adapter.in.rest.onboarding;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.HardRuleDraft;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A hard rule.
 *
 * @param key     {@code null} to make one of the label
 * @param fail    when the vacancy is filtered out; {@code null} when the rule only marks
 * @param unclear when the vacancy passes with the rule's mark; {@code null} when the rule never marks
 * @param pass    what passes, for the agent; {@code null} when the rule gives none
 * @param countries ISO codes of the countries the rule allows places in, only on a rule with {@code fail};
 *                  {@code null} when the rule names none
 */
record OnboardingHardRule(
        @Nullable String key,
        @Nullable String label,
        @Nullable String fail,
        @Nullable String unclear,
        @Nullable String pass,
        @Nullable List<String> countries) {

    HardRuleDraft toDraft() {
        return new HardRuleDraft(
                key,
                Requests.required(label, "criteria.hardRules[].label"),
                fail,
                unclear,
                pass,
                OnboardingRequest.orEmpty(countries));
    }
}
