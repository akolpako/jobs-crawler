package io.github.akolpako.jobscrawler.application.port.in.place;

import io.github.akolpako.jobscrawler.application.port.in.shared.RequestRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;

/** A request names a place that is not stored. */
public class UnknownPlaceException extends LocalizedException {

    public UnknownPlaceException(String id) {
        super(RequestRefusal.UNKNOWN_PLACE.with(id), null);
    }
}
