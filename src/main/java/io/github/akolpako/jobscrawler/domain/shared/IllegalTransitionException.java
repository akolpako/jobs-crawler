package io.github.akolpako.jobscrawler.domain.shared;

/** The change is valid in itself, but the current state of the entity does not allow it. */
public final class IllegalTransitionException extends RefusedException {

    public IllegalTransitionException(Message message) {
        super(message, null);
    }
}
