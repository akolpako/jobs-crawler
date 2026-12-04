package io.github.akolpako.jobscrawler.application.port.in.vacancy;

import io.github.akolpako.jobscrawler.application.port.in.shared.RequestRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;

/** A request names a vacancy that is not stored. */
public class UnknownVacancyException extends LocalizedException {

    private final String id;

    public UnknownVacancyException(String id) {
        super(RequestRefusal.UNKNOWN_VACANCY.with(id), null);
        this.id = id;
    }

    /** The vacancy the request named. */
    public String id() {
        return id;
    }
}
