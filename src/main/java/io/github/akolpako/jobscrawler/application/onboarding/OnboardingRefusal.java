package io.github.akolpako.jobscrawler.application.onboarding;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of the onboarding. */
enum OnboardingRefusal implements MessageKey {
    ALREADY_CONFIGURED,
    /** Values: the part and the refusal of the domain. */
    INVALID_PART;

    @Override
    public String key() {
        return "onboarding." + name().toLowerCase(Locale.ROOT);
    }
}
