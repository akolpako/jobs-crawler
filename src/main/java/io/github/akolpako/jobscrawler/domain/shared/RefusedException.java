package io.github.akolpako.jobscrawler.domain.shared;

import org.jspecify.annotations.Nullable;

/**
 * A refusal of the domain: the request is wrong, not the code. The message is for the client (the user or the agent)
 * and says what to change. Anything else thrown by a use case is a fault of the server.
 */
public abstract sealed class RefusedException extends RuntimeException
        permits InvalidValueException, IllegalTransitionException {

    RefusedException(String message, @Nullable Throwable cause) {
        super(message, cause);
    }

    @Override
    public String getMessage() {
        return String.valueOf(super.getMessage());
    }
}
