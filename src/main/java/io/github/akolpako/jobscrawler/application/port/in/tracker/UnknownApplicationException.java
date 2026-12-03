package io.github.akolpako.jobscrawler.application.port.in.tracker;

/** A request names an application that is not stored. */
public class UnknownApplicationException extends RuntimeException {

    public UnknownApplicationException(String id) {
        super("Unknown application '" + id + "'");
    }
}
