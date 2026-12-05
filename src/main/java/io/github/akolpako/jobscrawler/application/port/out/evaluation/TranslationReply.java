package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** What the model answered on a translation: the language of the text and its translation, or none. */
public sealed interface TranslationReply {

    TokenUsage usage();

    /**
     * @param sourceLanguage the language of the original as the model named it, an ISO 639-1 code
     * @param text           the whole text in the main language; {@code null} when it is in that language already
     */
    record Translated(String sourceLanguage, @Nullable String text, TokenUsage usage) implements TranslationReply {

        public Translated {
            Objects.requireNonNull(sourceLanguage, "sourceLanguage");
            Objects.requireNonNull(usage, "usage");
        }
    }

    /** @param problem English, why there is no translation: the model gave none, or not in the shape asked for */
    record NotTranslated(String problem, TokenUsage usage) implements TranslationReply {

        public NotTranslated {
            Objects.requireNonNull(problem, "problem");
            Objects.requireNonNull(usage, "usage");
        }
    }
}
