package io.github.akolpako.jobscrawler.application.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of the decisions on a vacancy. */
enum DecisionRefusal implements MessageKey {
    ONLY_FILTERED_GOES_BACK,
    UNKNOWN_REJECT_REASON;

    @Override
    public String key() {
        return "vacancy." + name().toLowerCase(Locale.ROOT);
    }
}
