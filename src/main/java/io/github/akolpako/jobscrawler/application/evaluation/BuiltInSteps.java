package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationGuideQuery;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.Objects;

/**
 * What the steps of the built-in evaluation work with: the same batches and submissions the agent has, the model, the
 * guides and what tells the language and the criteria.
 *
 * @param waiting  what waits for the evaluation, and the use case the steps take batches from and submit to
 * @param settings for the main language the model writes its own texts in
 */
public record BuiltInSteps(
        WaitingWork waiting,
        EvaluationModel model,
        EvaluationGuideQuery guides,
        CriteriaRepository criteria,
        SettingsRepository settings) {

    public BuiltInSteps {
        Objects.requireNonNull(waiting, "waiting");
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(guides, "guides");
        Objects.requireNonNull(criteria, "criteria");
        Objects.requireNonNull(settings, "settings");
    }

    MainLanguage language() {
        return settings.find().map(Settings::language).orElse(MainLanguage.EN);
    }
}
