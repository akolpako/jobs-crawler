package io.github.akolpako.jobscrawler.domain.shared;

import java.util.Locale;

/** Refusals that several resources share. */
public enum SharedRefusal implements MessageKey {
    BLANK,
    UNKNOWN_LANGUAGE,
    PAGING,
    JOINED;

    @Override
    public String key() {
        return "shared." + name().toLowerCase(Locale.ROOT);
    }
}
