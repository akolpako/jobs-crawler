package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;
import io.github.akolpako.jobscrawler.domain.shared.Message;

/** The request does not fit the current state, such as a status change the vacancy's status does not allow; 409. */
public class ConflictException extends LocalizedException {

    public ConflictException(Message message) {
        super(message, null);
    }
}
