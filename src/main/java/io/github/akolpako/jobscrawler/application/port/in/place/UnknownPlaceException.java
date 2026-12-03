package io.github.akolpako.jobscrawler.application.port.in.place;

/** A request names a place that is not stored. */
public class UnknownPlaceException extends RuntimeException {

    public UnknownPlaceException(String id) {
        super("Unknown place '" + id + "'");
    }
}
