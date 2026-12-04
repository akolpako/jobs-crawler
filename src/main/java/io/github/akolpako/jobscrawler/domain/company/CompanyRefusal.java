package io.github.akolpako.jobscrawler.domain.company;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of a company. */
public enum CompanyRefusal implements MessageKey {
    NEGATIVE_REVIEWS,
    INVALID_SUFFIX,
    LOGO_HINT;

    @Override
    public String key() {
        return "company." + name().toLowerCase(Locale.ROOT);
    }
}
