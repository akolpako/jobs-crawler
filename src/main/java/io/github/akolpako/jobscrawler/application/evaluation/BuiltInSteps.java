package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.company.ManageCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationGuideQuery;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.TranslateUseCase;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.Objects;

/**
 * What the steps of the built-in evaluation work with: the same batches and submissions the agent has, the model, the
 * guides, the same saving of a brief and of a translation the agent has, and what the steps read besides.
 *
 * @param waiting what waits for the evaluation, and the use case the steps take batches from and submit to
 */
public record BuiltInSteps(
        WaitingWork waiting, EvaluationModel model, EvaluationGuideQuery guides, StepSaving saving, StepStores stores) {

    public BuiltInSteps {
        Objects.requireNonNull(waiting, "waiting");
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(guides, "guides");
        Objects.requireNonNull(saving, "saving");
        Objects.requireNonNull(stores, "stores");
    }

    ManageCompaniesUseCase companies() {
        return saving.companies();
    }

    TranslateUseCase translations() {
        return saving.translations();
    }

    CriteriaRepository criteria() {
        return stores.criteria();
    }

    MainLanguage language() {
        return stores.settings().find().map(Settings::language).orElse(MainLanguage.EN);
    }
}
