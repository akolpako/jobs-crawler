package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationGuideQuery;
import io.github.akolpako.jobscrawler.application.port.in.place.LocateVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import java.util.Objects;

/**
 * What the card check of a collect run needs besides the stores: the AI settings, the model, its guide and the places
 * of the cards.
 */
public record CardScreeningParts(
        ModelAccess models, EvaluationModel model, EvaluationGuideQuery guides, LocateVacanciesUseCase places) {

    public CardScreeningParts {
        Objects.requireNonNull(models, "models");
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(guides, "guides");
        Objects.requireNonNull(places, "places");
    }
}
