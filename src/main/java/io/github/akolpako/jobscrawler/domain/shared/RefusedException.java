package io.github.akolpako.jobscrawler.domain.shared;

import org.jspecify.annotations.Nullable;

/**
 * A refusal of the domain: the request is wrong, not the code. The message is for the client (the user or the agent)
 * and says what to change, in the main language; {@link #getMessage()} is English for the log. Anything else thrown
 * by a use case is a fault of the server.
 */
public abstract sealed class RefusedException extends RuntimeException implements Localized
        permits InvalidValueException, IllegalTransitionException {

    private final transient Message message;

    RefusedException(Message message, @Nullable Throwable cause) {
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
