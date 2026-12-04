package io.github.akolpako.jobscrawler.domain.shared;

import java.util.List;

/**
 * The key of a text the server shows the user, such as {@code vacancy.not_linked}: the prefix is the resource. Its
 * template in each main language lies in {@code i18n/messages*.properties}; the keys are constants of an enum next to
 * the code that refuses.
 */
public interface MessageKey {

    String key();

    /** The message of this key with the values of its placeholders, in their order. */
    default Message with(Object... args) {
        return new Message(this, List.of(args));
    }
}
