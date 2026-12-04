package io.github.akolpako.jobscrawler.domain.shared;

/** The change is valid in itself, but the current state of the entity does not allow it. */
public final class IllegalTransitionException extends RefusedException {

    public IllegalTransitionException(Message message) {
        super(message, null);
    }

    /** A text without a key, the same in every language. */
    public IllegalTransitionException(String message) {
        super(Message.verbatim(message), null);
    }
}
