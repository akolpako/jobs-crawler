package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of the REST adapter itself: request data it cannot hand to a use case. */
public enum RestRefusal implements MessageKey {
    REQUIRED,
    INVALID_COMPANY,
    INVALID_SETTINGS,
    INVALID_SOURCE,
    INVALID_CRITERIA,
    INVALID_PATH,
    INVALID_APPLICATION,
    VALUE_MISSING,
    NEGATIVE_PAGE,
    UNKNOWN_KEY,
    FROM_AFTER_TO,
    ISO_DATE,
    REJECTION_NEEDS_REASON,
    STATUS,
    NOT_ZIP,
    NESTED_FILE,
    TOO_BIG,
    UNKNOWN_SCOPE,
    LOCATION_NEEDS_PLACE,
    NO_SETTINGS,
    NO_SOURCE,
    NO_VACANCY,
    AROUND_TWICE,
    UNKNOWN_DECISION,
    NO_CRITERIA,
    NO_RUN,
    PATHS_OR_REMOTE,
    NO_COMPANY,
    NO_LOGO,
    NO_PROPOSAL,
    CRON,
    INVALID_MEDIA_TYPES;

    @Override
    public String key() {
        return "rest." + name().toLowerCase(Locale.ROOT);
    }
}
