package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.company.ManageCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.TranslateUseCase;
import java.util.Objects;

/**
 * Where the steps of the built-in evaluation save what they write besides verdicts, through the use cases the agent
 * saves it with.
 *
 * @param companies    where a brief is saved
 * @param translations where a translation is saved
 */
public record StepSaving(ManageCompaniesUseCase companies, TranslateUseCase translations) {

    public StepSaving {
        Objects.requireNonNull(companies, "companies");
        Objects.requireNonNull(translations, "translations");
    }
}
