package io.github.akolpako.jobscrawler.application.port.out.tracker;

import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;
import io.github.akolpako.jobscrawler.domain.shared.Message;
import io.github.akolpako.jobscrawler.domain.tracker.Application;

/**
 * The application is already stored, usually just recorded by another call: one to the same vacancy, or, for an
 * application registered outside the pipeline, one with the same link or the same company, role and day.
 */
public class DuplicateApplicationException extends LocalizedException {

    private DuplicateApplicationException(Message message, Throwable cause) {
        super(message, cause);
    }

    private DuplicateApplicationException(Message message) {
        super(message, null);
    }

    /** {@code cause} is the refusal of the store. */
    public static DuplicateApplicationException of(Application application, Throwable cause) {
        return new DuplicateApplicationException(message(application), cause);
    }

    public static DuplicateApplicationException of(Application application) {
        return new DuplicateApplicationException(message(application));
    }

    private static Message message(Application application) {
        String vacancyId = application.vacancyId();
        if (vacancyId != null) {
            return StoreRefusal.DUPLICATE_APPLICATION_TO_VACANCY.with(vacancyId);
        }
        return StoreRefusal.DUPLICATE_APPLICATION.with(
                application.company(), application.role(), String.valueOf(application.appliedAt()));
    }
}
