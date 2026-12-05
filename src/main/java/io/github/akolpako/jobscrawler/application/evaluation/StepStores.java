package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import java.util.Objects;

/**
 * What the steps of the built-in evaluation read besides their batches.
 *
 * @param settings  for the main language the model writes its own texts in
 * @param vacancies for the earlier vacancies those of a rating batch may repeat
 * @param calendar  for the day a brief is fresh or a red flag recent on
 */
public record StepStores(
        CriteriaRepository criteria,
        SettingsRepository settings,
        VacancyRepository vacancies,
        PipelineCalendar calendar) {

    public StepStores {
        Objects.requireNonNull(criteria, "criteria");
        Objects.requireNonNull(settings, "settings");
        Objects.requireNonNull(vacancies, "vacancies");
        Objects.requireNonNull(calendar, "calendar");
    }
}
