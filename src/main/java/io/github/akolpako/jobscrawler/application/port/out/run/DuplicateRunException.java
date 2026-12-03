package io.github.akolpako.jobscrawler.application.port.out.run;

/** A running run of the same stage and source is already stored: one is open at a time on all instances. */
public class DuplicateRunException extends RuntimeException {

    public DuplicateRunException(String message, Throwable cause) {
        super(message, cause);
    }

    public DuplicateRunException(String message) {
        super(message);
    }
}
