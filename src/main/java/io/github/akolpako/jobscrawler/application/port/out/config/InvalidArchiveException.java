package io.github.akolpako.jobscrawler.application.port.out.config;

/** An archive or preset cannot be read; the message names the file and, where it applies, the line. */
public class InvalidArchiveException extends RuntimeException {

    public InvalidArchiveException(String message) {
        super(message);
    }

    public InvalidArchiveException(String message, Throwable cause) {
        super(message, cause);
    }
}
