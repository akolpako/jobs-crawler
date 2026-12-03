package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

/** The request does not fit the current state, such as a status change the vacancy's status does not allow; 409. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
