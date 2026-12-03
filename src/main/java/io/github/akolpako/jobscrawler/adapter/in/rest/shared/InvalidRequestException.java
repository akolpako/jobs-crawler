package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

/** The request is malformed or breaks a rule of the domain; answered with 400. */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
