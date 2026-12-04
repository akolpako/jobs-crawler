package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;
import io.github.akolpako.jobscrawler.domain.shared.Message;

/** The request is malformed or breaks a rule of the domain; answered with 400. */
public class InvalidRequestException extends LocalizedException {

    public InvalidRequestException(Message message) {
        super(message, null);
    }
}
