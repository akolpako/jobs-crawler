package io.github.akolpako.jobscrawler.application.config;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of the configuration use cases. */
enum ConfigurationRefusal implements MessageKey {
    UNKNOWN_PLACE,
    SOURCE_HAS_ADAPTER,
    SOURCE_RUNNING;

    @Override
    public String key() {
        return "config." + name().toLowerCase(Locale.ROOT);
    }
}
