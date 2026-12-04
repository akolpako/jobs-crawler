package io.github.akolpako.jobscrawler.application.port.in.tracker;

import io.github.akolpako.jobscrawler.application.port.in.shared.RequestRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;

/** A request names an application that is not stored. */
public class UnknownApplicationException extends LocalizedException {

    public UnknownApplicationException(String id) {
        super(RequestRefusal.UNKNOWN_APPLICATION.with(id), null);
    }
}
