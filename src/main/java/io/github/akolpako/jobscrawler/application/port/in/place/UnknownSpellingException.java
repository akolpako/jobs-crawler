package io.github.akolpako.jobscrawler.application.port.in.place;

/** A request names a spelling of a place that is not stored. */
public class UnknownSpellingException extends RuntimeException {

    public UnknownSpellingException(String key) {
        super("Unknown spelling '" + key + "'");
    }
}
