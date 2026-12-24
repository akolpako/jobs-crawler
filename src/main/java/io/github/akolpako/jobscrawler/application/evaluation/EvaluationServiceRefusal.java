package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of the evaluation use cases. */
enum EvaluationServiceRefusal implements MessageKey {
    BATCH_SIZE,
    NOTHING_SUBMITTED,
    REPEATED_VACANCIES,
    FOREIGN_VACANCIES,
    FOREIGN_VACANCIES_WITH_PLACES,
    VACANCY_REFUSED;

    @Override
    public String key() {
        return "evaluation." + name().toLowerCase(Locale.ROOT);
    }
}
