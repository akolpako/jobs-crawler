package io.github.akolpako.jobscrawler.domain.tracker;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of an application and its timeline. */
public enum TrackerRefusal implements MessageKey {
    UNKNOWN_STATUS,
    APPLIED_IN_EVENT,
    NOTE_TOO_LONG,
    TOO_MANY_EVENTS,
    APPLIED_AFTER_FIRST_EVENT,
    APPLIED_AFTER_TODAY,
    EVENT_EMPTY,
    EVENT_BEFORE_APPLIED,
    EVENT_AFTER_TODAY,
    STATUS_BEFORE_LAST,
    STATUS_FINAL,
    TRANSITION,
    FIELD_TOO_LONG,
    PREPARATION_NOT_MOVED,
    COMPANY_ROLE_BLANK,
    NOTHING_TO_CHANGE;

    @Override
    public String key() {
        return "tracker." + name().toLowerCase(Locale.ROOT);
    }
}
