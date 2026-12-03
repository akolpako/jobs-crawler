package io.github.akolpako.jobscrawler.application.port.out.collect;

/** The source failed on its side (5xx) or did not answer in time. The same request may succeed later. */
public class SourceUnavailableException extends SourceException {

    public SourceUnavailableException(String message) {
        super(message);
    }

    public SourceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
