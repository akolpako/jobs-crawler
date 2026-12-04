package io.github.akolpako.jobscrawler.application.port.out.shared;

import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;
import io.github.akolpako.jobscrawler.domain.shared.Message;

/**
 * A write was refused because the stored document changed since it was read (optimistic locking): another
 * call or another instance wrote it first, or it is gone. Read it again and decide again.
 */
public class ConcurrentUpdateException extends LocalizedException {

    public ConcurrentUpdateException(Message message) {
        super(message, null);
    }

    public ConcurrentUpdateException(Message message, Throwable cause) {
        super(message, cause);
    }
}
