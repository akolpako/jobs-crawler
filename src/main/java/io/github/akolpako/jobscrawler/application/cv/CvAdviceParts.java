package io.github.akolpako.jobscrawler.application.cv;

import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvAdviceModel;
import io.github.akolpako.jobscrawler.domain.cv.CvChecks;
import java.util.Objects;

/**
 * What a call for recommendations works with besides the stores: the AI settings and the key, the model, the guides
 * and the checks without a model, whose findings go with the call.
 */
public record CvAdviceParts(ModelAccess models, CvAdviceModel model, CvGuides guides, CvChecks checks) {

    public CvAdviceParts {
        Objects.requireNonNull(models, "models");
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(guides, "guides");
        Objects.requireNonNull(checks, "checks");
    }
}
