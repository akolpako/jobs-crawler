package io.github.akolpako.jobscrawler.application.port.in.place;

import io.github.akolpako.jobscrawler.application.port.in.shared.RequestRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;

/** A request names a spelling of a place that is not stored. */
public class UnknownSpellingException extends LocalizedException {

    public UnknownSpellingException(String id) {
        super(RequestRefusal.UNKNOWN_SPELLING.with(id), null);
    }
}
