package io.github.akolpako.jobscrawler.domain.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * The translation of a vacancy's text into one of the main languages, made by the rating agent. The original text
 * does not change; quotes are checked against the original only. A translation into a language other than the
 * current main one stays as it is.
 *
 * @param sourceLanguage the language of the original text, an ISO 639-1 code such as {@code de}
 * @param targetLanguage the language the text is translated into
 * @param text           the translation; {@code null} exactly when the original is in the target language already:
 *                       there is nothing to translate, and the vacancy is not handed out for translation again
 * @param at             when the agent submitted it
 */
public record Translation(
        String sourceLanguage,
        MainLanguage targetLanguage,
        @Nullable String text,
        Instant at) {

    private static final Pattern LANGUAGE = Pattern.compile("[a-z]{2}");

    public Translation {
        Objects.requireNonNull(sourceLanguage, "sourceLanguage");
        Objects.requireNonNull(targetLanguage, "targetLanguage");
        Objects.requireNonNull(at, "at");
        if (!LANGUAGE.matcher(sourceLanguage).matches()) {
            throw new InvalidValueException(
                    "sourceLanguage must be an ISO 639-1 code such as de or fr, not \"" + sourceLanguage + "\"");
        }
        if (targetLanguage.key().equals(sourceLanguage)) {
            if (text != null) {
                throw new InvalidValueException(
                        "A text in the target language needs no translation: leave the text out");
            }
        } else {
            Texts.requireNonBlank(text, "text");
        }
    }

    /**
     * The agent's translation of {@code original}.
     *
     * @param targetLanguage the key of a main language, as the agent may write it: {@code RU }
     * @param translated     {@code null} or blank when the original is in the target language
     * @throws InvalidValueException when a language is not a code or the target not a main language, the
     *                               translation is missing for different languages or given for equal ones, or it is
     *                               so much shorter than the original that it is a summary
     *                               ({@link Vacancy#MIN_TRANSLATION_SHARE})
     */
    public static Translation of(
            String sourceLanguage, String targetLanguage, @Nullable String translated, String original, Instant now) {
        Translation next = new Translation(
                languageCode(sourceLanguage),
                MainLanguage.of(languageCode(targetLanguage)),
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

    /** Whether there is a translated text to show; {@code false} for a text in the target language already. */
    public boolean translated() {
        return text != null;
    }
}
