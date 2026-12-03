package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * @param sourceLanguage the language of the original, ISO 639-1; {@code en} when it is in English
 * @param text           {@code null} when the original is in English: nothing to show
 */
record TranslationBody(String sourceLanguage, @Nullable String text, Instant at) {

    static @Nullable TranslationBody from(@Nullable Translation translation) {
        return translation == null
                ? null
                : new TranslationBody(translation.sourceLanguage(), translation.text(), translation.at());
    }
}
