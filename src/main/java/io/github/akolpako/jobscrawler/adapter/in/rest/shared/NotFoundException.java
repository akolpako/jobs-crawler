package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

/** The resource of the request does not exist; answered with 404. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
