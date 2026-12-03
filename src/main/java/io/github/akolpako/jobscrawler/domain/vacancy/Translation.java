package io.github.akolpako.jobscrawler.domain.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * The English translation of a vacancy's text, made by the rating agent. The original text does not
 * change; quotes are checked against the original only.
 *
 * @param sourceLanguage the language of the original text, an ISO 639-1 code such as {@code de};
 *                       {@value #ENGLISH} when the text is in English already
 * @param text           the translation; {@code null} when the original is in English: there is nothing to translate,
 *                       and the vacancy is not handed out for translation again
 * @param at             when the agent submitted it
 */
public record Translation(String sourceLanguage, @Nullable String text, Instant at) {

    /** The language translations are made into. */
    public static final String ENGLISH = "en";

    private static final Pattern LANGUAGE = Pattern.compile("[a-z]{2}");

    public Translation {
        Objects.requireNonNull(sourceLanguage, "sourceLanguage");
        Objects.requireNonNull(at, "at");
        if (!LANGUAGE.matcher(sourceLanguage).matches()) {
            throw new InvalidValueException(
                    "sourceLanguage must be an ISO 639-1 code such as de or fr, not \"" + sourceLanguage + "\"");
        }
        if (ENGLISH.equals(sourceLanguage)) {
            if (text != null) {
                throw new InvalidValueException("A text in English needs no translation: leave the text out");
            }
        } else {
            Texts.requireNonBlank(text, "text");
        }
    }

    /**
     * The agent's translation of {@code original}.
     *
     * @param translated {@code null} or blank when the original is in English
     * @throws InvalidValueException when the language is not a code, the translation is missing for another
     *                               language or given for English, or it is so much shorter than the original that
     *                               it is a summary ({@link Vacancy#MIN_TRANSLATION_SHARE})
     */
    public static Translation of(String sourceLanguage, @Nullable String translated, String original, Instant now) {
        Translation next = new Translation(
                languageCode(sourceLanguage),
                translated == null || translated.isBlank() ? null : translated.strip(),
                now);
        String nextText = next.text();
        int length = original.strip().length();
        if (nextText != null && nextText.length() < length * Vacancy.MIN_TRANSLATION_SHARE) {
            throw new InvalidValueException("The translation has " + nextText.length()
                    + " characters for a text of " + length
                    + ": translate the whole text, keeping its paragraphs and lists, do not summarise it");
        }
        return next;
    }

    /** The language code as the agent may write it: {@code DE }, {@code de}. */
    public static String languageCode(String value) {
        return value.strip().toLowerCase(Locale.ROOT);
    }

    /** Whether there is a translated text to show; {@code false} for a text in English. */
    public boolean translated() {
        return text != null;
    }
}
