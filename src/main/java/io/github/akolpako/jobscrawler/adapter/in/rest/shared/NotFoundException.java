package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;
import io.github.akolpako.jobscrawler.domain.shared.Message;

/** The resource of the request does not exist; answered with 404. */
public class NotFoundException extends LocalizedException {

    public NotFoundException(Message message) {
        super(message, null);
    }
}
