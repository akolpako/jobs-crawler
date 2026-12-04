package io.github.akolpako.jobscrawler.domain.shared;

import org.jspecify.annotations.Nullable;

/**
 * An exception outside the domain whose text reaches the client, such as a port's refusal of an unknown id: the
 * adapter writes {@link #message()} in the main language, while {@link #getMessage()} is English for the log.
 */
public abstract class LocalizedException extends RuntimeException implements Localized {

    private final transient Message message;

    protected LocalizedException(Message message, @Nullable Throwable cause) {
        super(message.in(MainLanguage.EN), cause);
        this.message = message;
    }

    @Override
    public Message message() {
        return message;
    }

    @Override
    public String getMessage() {
        return String.valueOf(super.getMessage());
    }
}
