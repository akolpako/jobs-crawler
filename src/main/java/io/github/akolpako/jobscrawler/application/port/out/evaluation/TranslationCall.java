package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.Objects;

/**
 * One call for the translation of the text of one rated vacancy into the main language.
 *
 * @param guide how to translate, the same text the agent reads
 * @param text  the original text of the vacancy
 */
public record TranslationCall(ModelTarget target, String guide, MainLanguage language, String text) {

    public TranslationCall {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(guide, "guide");
        Objects.requireNonNull(language, "language");
        Objects.requireNonNull(text, "text");
    }
}
