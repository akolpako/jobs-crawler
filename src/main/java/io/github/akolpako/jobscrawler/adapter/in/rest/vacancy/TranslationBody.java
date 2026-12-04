package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * @param sourceLanguage the language of the original, ISO 639-1
 * @param targetLanguage the language the text is translated into; {@code en} for translations stored before it was
 *                       recorded
 * @param text           {@code null} when the original is in the target language already: nothing to show
 */
record TranslationBody(
        String sourceLanguage,
        @KeysOf(MainLanguage.class) String targetLanguage,
        @Nullable String text,
        Instant at) {

    static @Nullable TranslationBody from(@Nullable Translation translation) {
        return translation == null
                ? null
                : new TranslationBody(
                        translation.sourceLanguage(),
                        translation.targetLanguage().key(),
                        translation.text(),
                        translation.at());
    }
}
