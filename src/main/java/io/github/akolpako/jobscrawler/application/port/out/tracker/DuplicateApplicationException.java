package io.github.akolpako.jobscrawler.application.port.out.tracker;

import io.github.akolpako.jobscrawler.domain.tracker.Application;

/**
 * The application is already stored, usually just recorded by another call: one to the same vacancy, or, for an
 * application registered outside the pipeline, one with the same link or the same company, role and day.
 */
public class DuplicateApplicationException extends RuntimeException {

    private DuplicateApplicationException(String message, Throwable cause) {
        super(message, cause);
    }

    private DuplicateApplicationException(String message) {
        super(message);
    }

    /** {@code cause} is the refusal of the store. */
    public static DuplicateApplicationException of(Application application, Throwable cause) {
        return new DuplicateApplicationException(message(application), cause);
    }

    public static DuplicateApplicationException of(Application application) {
        return new DuplicateApplicationException(message(application));
    }

    private static String message(Application application) {
        String vacancyId = application.vacancyId();
        if (vacancyId != null) {
            return "An application to vacancy " + vacancyId + " is already stored";
        }
        return "Another application to " + application.company() + " as " + application.role() + " sent on "
                + application.appliedAt() + " is already stored";
    }
}
