package io.github.akolpako.jobscrawler.application.port.out.shared;

/**
 * A write was refused because the stored document changed since it was read (optimistic locking): another
 * call or another instance wrote it first, or it is gone. Read it again and decide again.
 */
public class ConcurrentUpdateException extends RuntimeException {

    public ConcurrentUpdateException(String message) {
        super(message);
    }

    public ConcurrentUpdateException(String message, Throwable cause) {
        super(message, cause);
    }
}
