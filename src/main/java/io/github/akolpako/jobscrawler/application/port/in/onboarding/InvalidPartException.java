package io.github.akolpako.jobscrawler.application.port.in.onboarding;

import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;
import io.github.akolpako.jobscrawler.domain.shared.Message;
import java.util.Objects;

/**
 * A part of the onboarding breaks a rule of the domain; the client leads the user back to its page.
 *
 * @see Onboarding
 */
public class InvalidPartException extends LocalizedException {

    private final String part;

    /**
     * @param part    which part: {@code language}, {@code countries}, {@code keywords}, {@code titleRules},
     *                {@code criteria} or {@code sources}
     * @param message the refusal, naming the part
     */
    public InvalidPartException(String part, Message message, Throwable cause) {
        super(message, cause);
        this.part = Objects.requireNonNull(part, "part");
    }

    public String part() {
        return part;
    }
}
