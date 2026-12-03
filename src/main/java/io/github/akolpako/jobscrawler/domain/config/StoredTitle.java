package io.github.akolpako.jobscrawler.domain.config;

import java.util.Objects;

/** The title of a stored vacancy and what became of the vacancy, for the audit of the title rules. */
public record StoredTitle(String id, String title, TitleOutcome outcome) {

    public StoredTitle {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(outcome, "outcome");
    }
}
