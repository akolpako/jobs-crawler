package io.github.akolpako.jobscrawler.application.port.in.config;

import io.github.akolpako.jobscrawler.application.port.in.shared.RequestRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;

/** A request names a source that has no configuration. */
public class UnknownSourceException extends LocalizedException {

    public UnknownSourceException(String id) {
        super(RequestRefusal.UNKNOWN_SOURCE.with(id), null);
    }
}
