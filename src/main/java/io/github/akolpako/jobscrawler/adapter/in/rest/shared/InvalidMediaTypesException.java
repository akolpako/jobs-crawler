package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import io.github.akolpako.jobscrawler.domain.shared.Message;

/** A header of the request that carries media types does not parse; answered with 400 that is not negotiated. */
class InvalidMediaTypesException extends InvalidRequestException {

    InvalidMediaTypesException(Message message) {
        super(message);
    }
}
