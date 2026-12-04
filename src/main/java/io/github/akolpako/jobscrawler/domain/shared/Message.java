package io.github.akolpako.jobscrawler.domain.shared;

import java.text.MessageFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.ResourceBundle;

/**
 * A text for the user as a key and the values of its placeholders, written in a language only when it is shown.
 * Templates are {@link MessageFormat} patterns from {@code i18n/messages*.properties}; a key missing in a language
 * falls back to English, never to the language of the JVM. A value is a {@code String}, a {@code Number} (written as
 * plain digits) or another {@code Message} (written in the same language); input of the user or the agent is always
 * a value, never a template.
 */
public record Message(MessageKey key, List<Object> args) {

    private static final String BUNDLE = "i18n/messages";
    private static final MessageKey VERBATIM = () -> "verbatim";

    public Message {
        Objects.requireNonNull(key, "key");
        args = List.copyOf(args);
        for (Object arg : args) {
            if (!(arg instanceof String || arg instanceof Number || arg instanceof Message)) {
                throw new IllegalArgumentException(
                        "A message takes strings, numbers and messages, not " + arg.getClass());
            }
        }
    }

    /** A text without a key, the same in every language: for refusals not yet moved to keys. */
    public static Message verbatim(String text) {
        return new Message(VERBATIM, List.of(text));
    }

    public String in(MainLanguage language) {
        if (key == VERBATIM) {
            return (String) args.getFirst();
        }
        Locale locale = Locale.of(language.key());
        ResourceBundle bundle = ResourceBundle.getBundle(
                BUNDLE,
                locale,
                Message.class.getClassLoader(),
                ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
        Object[] values = args.stream().map(arg -> value(arg, language)).toArray();
        return new MessageFormat(bundle.getString(key.key()), locale).format(values);
    }

    private static Object value(Object arg, MainLanguage language) {
        return switch (arg) {
            case Message message -> message.in(language);
            case Number number -> String.valueOf(number);
            default -> arg;
        };
    }
}
