package io.github.akolpako.jobscrawler.domain.model;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of the AI settings and the key of a provider. */
public enum ModelRefusal implements MessageKey {
    CHOICE_INVALID,
    AUTO_UNSUPPORTED,
    MODEL_NAME,
    VACANCIES_PER_STAGE,
    COST_USD,
    KEY_FORMAT,
    KEY_MISSING,
    KEY_REJECTED,
    PROVIDER_UNREACHABLE,
    PRICE_UNKNOWN,
    USAGE_DAYS;

    @Override
    public String key() {
        return "model." + name().toLowerCase(Locale.ROOT);
    }
}
