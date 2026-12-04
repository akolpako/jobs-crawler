package io.github.akolpako.jobscrawler.application.port.out.config;

import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;
import io.github.akolpako.jobscrawler.domain.shared.Message;

/** An archive or preset cannot be read; the message names the file and, where it applies, the line. */
public class InvalidArchiveException extends LocalizedException {

    public InvalidArchiveException(Message message) {
        super(message, null);
    }

    public InvalidArchiveException(Message message, Throwable cause) {
        super(message, cause);
    }
}
