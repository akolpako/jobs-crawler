package io.github.akolpako.jobscrawler.domain.model;

import java.util.Locale;

/** The service whose model evaluates vacancies. */
public enum ProviderKind {
    ANTHROPIC;

    /** The lower-case key clients send and see: {@code anthropic}. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
