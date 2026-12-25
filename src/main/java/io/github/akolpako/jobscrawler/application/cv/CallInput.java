package io.github.akolpako.jobscrawler.application.cv;

import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What a call reads as it starts: the CV, the vacancy of a call for one, and what opens the provider.
 *
 * @param vacancy {@code null} for the general recommendations
 */
record CallInput(Cv cv, @Nullable Vacancy vacancy, ProviderAccess access) {

    CallInput {
        Objects.requireNonNull(cv, "cv");
        Objects.requireNonNull(access, "access");
    }
}
