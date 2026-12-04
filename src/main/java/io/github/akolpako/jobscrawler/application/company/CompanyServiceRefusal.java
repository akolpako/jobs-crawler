package io.github.akolpako.jobscrawler.application.company;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of the company use cases. */
enum CompanyServiceRefusal implements MessageKey {
    SELF_MERGE;

    @Override
    public String key() {
        return "company." + name().toLowerCase(Locale.ROOT);
    }
}
