package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviceAvailability;
import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * Whether the server can call a model for recommendations now.
 *
 * @param blockedBy   {@code null} when it can
 * @param estimateUsd about what one call costs, in dollars; {@code null} when the server knows no price of the model
 */
record CvAdviceBody(
        boolean canRun,
        @KeysOf(AdviceAvailability.Blocker.class) @Nullable String blockedBy,
        @Nullable BigDecimal estimateUsd) {

    static CvAdviceBody from(AdviceAvailability availability) {
        return new CvAdviceBody(
                availability.canRun(), ApiKeys.ofNullable(availability.blockedBy()), availability.estimateUsd());
    }
}
