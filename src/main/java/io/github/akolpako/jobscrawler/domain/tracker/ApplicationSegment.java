package io.github.akolpako.jobscrawler.domain.tracker;

import java.time.LocalDate;
import java.util.Locale;

/** A part of the list of applications the user looks at. */
public enum ApplicationSegment {
    /** Still waiting for an outcome: applied, interview or offer. */
    OPEN,
    /** Asking for a reminder today. */
    FOLLOW_UP,
    /** Ended: rejected, withdrawn or no_response. */
    CLOSED,
    ALL;

    /** The lower-case key clients send and see: {@code follow_up}. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Whether {@code application} belongs here on day {@code today}. */
    public boolean includes(Application application, LocalDate today) {
        return switch (this) {
            case OPEN ->
                switch (application.status()) {
                    case APPLIED, INTERVIEW, OFFER -> true;
                    case REJECTED, WITHDRAWN, NO_RESPONSE -> false;
                };
            case FOLLOW_UP -> application.reminder(today).isPresent();
            case CLOSED -> !OPEN.includes(application, today);
            case ALL -> true;
        };
    }
}
