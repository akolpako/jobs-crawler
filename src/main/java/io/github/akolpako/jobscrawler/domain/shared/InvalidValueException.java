package io.github.akolpako.jobscrawler.domain.shared;

/** A value given by the client breaks a rule of the domain: a blank text, an unknown key, a quote not in the text. */
public final class InvalidValueException extends RefusedException {

    public InvalidValueException(Message message) {
        super(message, null);
    }

    public InvalidValueException(Message message, Throwable cause) {
        super(message, cause);
    }

    /** A text without a key, the same in every language. */
    public InvalidValueException(String message) {
        super(Message.verbatim(message), null);
    }

    /** A text without a key, the same in every language. */
    public InvalidValueException(String message, Throwable cause) {
        super(Message.verbatim(message), cause);
    }
}
