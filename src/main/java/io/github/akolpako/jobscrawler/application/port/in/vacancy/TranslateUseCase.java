package io.github.akolpako.jobscrawler.application.port.in.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import org.jspecify.annotations.Nullable;

/**
 * Takes the agent's translations of vacancy texts: one call per vacancy, since a batch of
 * translations would make one call too long.
 */
public interface TranslateUseCase {

    /**
     * Stores the translation of a vacancy's text, or that the text is in the target language already, replacing an
     * earlier one.
     *
     * @param sourceLanguage the language of the text, an ISO 639-1 code such as {@code de}
     * @param targetLanguage the key of the main language the text is translated into: {@code en}, {@code ru} or
     *                       {@code de}
     * @param text           the whole text in the target language; {@code null} when the languages are equal
     * @return the vacancy as stored
     * @throws UnknownVacancyException  when no vacancy has the id
     * @throws IllegalTransitionException    when the vacancy did not pass the hard rules
     * @throws InvalidValueException when the language or the translation is not acceptable, see
     *                                  {@link Vacancy#translate}
     */
    Vacancy translate(String vacancyId, String sourceLanguage, String targetLanguage, @Nullable String text);
}
