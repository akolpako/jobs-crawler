package io.github.akolpako.jobscrawler.application.port.out.collect;

/** A request to a vacancy source failed. Repeating the same request will not help. */
public class SourceException extends RuntimeException {

    public SourceException(String message) {
        super(message);
    }

    public SourceException(String message, Throwable cause) {
        super(message, cause);
    }
}
