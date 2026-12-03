package io.github.akolpako.jobscrawler.domain.tracker;

import java.util.Locale;

/** What an open application asks of the user after a silence. */
public enum ApplicationReminder {
    /** Time to write to the company: no follow-up was sent yet. */
    FOLLOW_UP,
    /** The follow-up got no answer either: time to close the application as no_response. */
    NO_ANSWER;

    /** The lower-case key clients see: {@code follow_up}. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
