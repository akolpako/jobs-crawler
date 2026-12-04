package io.github.akolpako.jobscrawler.domain.duplicate;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of duplicates: their words, links and merges. */
public enum DuplicateRefusal implements MessageKey {
    SINGLE_LEVEL_WORDS,
    BLANK_ENTRY,
    REPEATED_ENTRY,
    NOT_LINKED,
    SELF_MERGE,
    MERGE_INTO_OWN_DUPLICATE,
    SELF_COMPARE;

    @Override
    public String key() {
        return "duplicate." + name().toLowerCase(Locale.ROOT);
    }
}
