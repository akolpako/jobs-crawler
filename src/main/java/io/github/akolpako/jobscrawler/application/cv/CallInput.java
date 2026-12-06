package io.github.akolpako.jobscrawler.application.cv;

import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What a call reads as it starts: the CV, the vacancy of a call for one, and the key.
 *
 * @param vacancy {@code null} for the general recommendations
 */
record CallInput(Cv cv, @Nullable Vacancy vacancy, ApiKey key) {

    CallInput {
        Objects.requireNonNull(cv, "cv");
        Objects.requireNonNull(key, "key");
    }
}
