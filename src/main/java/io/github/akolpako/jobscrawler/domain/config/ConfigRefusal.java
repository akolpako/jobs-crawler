package io.github.akolpako.jobscrawler.domain.config;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of the settings and the sources. */
public enum ConfigRefusal implements MessageKey {
    UNKNOWN_ZONE,
    INVALID_TITLE_WORD,
    SOURCE_LIMITS,
    NEGATIVE_MIN_INTERVAL,
    REQUESTS_PER_DAY,
    REPEATED_ENTRY,
    REEVALUATE_DAYS,
    DEDUP_THRESHOLD;

    @Override
    public String key() {
        return "config." + name().toLowerCase(Locale.ROOT);
    }
}
