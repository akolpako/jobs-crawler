package io.github.akolpako.jobscrawler.adapter.in.rest.onboarding;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.RuleDraft;
import org.jspecify.annotations.Nullable;

/**
 * A plus or a minus.
 *
 * @param weight what the rule adds to the raw score: 0 or more for a plus, 0 or less for a minus
 * @param label  a short name; {@code null} when the start of the text serves
 */
record OnboardingRule(
        @Nullable Integer n,
        @Nullable String text,
        @Nullable Integer weight,
        @Nullable String label) {

    RuleDraft toDraft(String field) {
        return new RuleDraft(
                Requests.required(n, field + "[].n"),
                Requests.required(text, field + "[].text"),
                Requests.required(weight, field + "[].weight"),
                label);
    }
}
