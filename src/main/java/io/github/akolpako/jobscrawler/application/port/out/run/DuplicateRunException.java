package io.github.akolpako.jobscrawler.application.port.out.run;

import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;
import io.github.akolpako.jobscrawler.domain.shared.Message;

/**
 * A running run of the same stage and source is already stored: one is open at a time on all instances.
 */
public class DuplicateRunException extends LocalizedException {

    public DuplicateRunException(Message message) {
        super(message, null);
    }

    public DuplicateRunException(Message message, Throwable cause) {
        super(message, cause);
    }
}
