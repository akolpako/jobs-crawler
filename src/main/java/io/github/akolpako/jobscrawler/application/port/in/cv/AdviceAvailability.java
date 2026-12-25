package io.github.akolpako.jobscrawler.application.port.in.cv;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * Whether the server can call a model for recommendations now, and about what a call costs.
 *
 * @param blockedBy   {@code null} when a call is possible
 * @param estimateUsd {@code null} when the server knows no price of the model the call would use
 */
public record AdviceAvailability(
        @Nullable Blocker blockedBy, @Nullable BigDecimal estimateUsd) {

    public enum Blocker {
        /** The user gave Prepare to the agent. */
        BY_AGENT,
        KEY_MISSING,
        ADVICE_OFF,
        NO_TEXT
    }

    public boolean canRun() {
        return blockedBy == null;
    }
}
