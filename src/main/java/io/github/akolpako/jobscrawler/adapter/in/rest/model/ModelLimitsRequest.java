package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * The limits to save. Fields are {@code @Nullable} because a request body may omit them; {@link #toDomain} rejects a
 * missing one.
 *
 * @param vacanciesPerStage from 1 to 1000
 * @param costUsd           from 0 to 1000, at most in cents; 0 means no limit by money, the default
 */
record ModelLimitsRequest(
        @Nullable Integer vacanciesPerStage, @Nullable BigDecimal costUsd) {

    ModelLimits toDomain() {
        return new ModelLimits(
                Requests.required(vacanciesPerStage, "limits.vacanciesPerStage"),
                Requests.required(costUsd, "limits.costUsd"));
    }
}
