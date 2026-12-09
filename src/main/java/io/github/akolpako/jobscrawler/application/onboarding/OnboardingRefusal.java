package io.github.akolpako.jobscrawler.application.onboarding;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of the onboarding. */
enum OnboardingRefusal implements MessageKey {
    ALREADY_CONFIGURED,
    /** Values: the part and the refusal of the domain. */
    INVALID_PART,
    NO_COUNTRY,
    /** Values: the id of the source and its countries. */
    SOURCE_OUTSIDE_COUNTRIES;

    @Override
    public String key() {
        return "onboarding." + name().toLowerCase(Locale.ROOT);
    }
}
