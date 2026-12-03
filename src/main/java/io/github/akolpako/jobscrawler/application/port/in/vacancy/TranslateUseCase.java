package io.github.akolpako.jobscrawler.application.port.in.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import org.jspecify.annotations.Nullable;

/**
 * Takes the agent's English translations of vacancy texts: one call per vacancy, since a batch of
 * translations would make one call too long.
 */
public interface TranslateUseCase {

    /**
     * Stores the translation of a vacancy's text, or that the text is in English already, replacing an earlier one.
     *
     * @param sourceLanguage the language of the text, an ISO 639-1 code such as {@code de}; {@code en} for a text in
     *                       English
     * @param text           the whole text in English; {@code null} for a text in English
     * @return the vacancy as stored
     * @throws UnknownVacancyException  when no vacancy has the id
     * @throws IllegalTransitionException    when the vacancy did not pass the hard rules
     * @throws InvalidValueException when the language or the translation is not acceptable, see
     *                                  {@link Vacancy#translate}
     */
    Vacancy translate(String vacancyId, String sourceLanguage, @Nullable String text);
}
