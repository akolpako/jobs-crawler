package io.github.akolpako.jobscrawler.application.port.in.cv;

import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Whether the server can call a model for recommendations now, and about what a call costs.
 *
 * @param blockedBy   {@code null} when a call is possible
 * @param provider    of the model of the task: it gets the CV; of a task that is off, the one of the rating
 * @param estimateUsd {@code null} when the server knows no price of the model the call would use
 */
public record AdviceAvailability(
        @Nullable Blocker blockedBy,
        ProviderKind provider,
        @Nullable BigDecimal estimateUsd) {

    public AdviceAvailability {
        Objects.requireNonNull(provider, "provider");
    }

    public enum Blocker {
        /** The user gave Prepare to the agent. */
        BY_AGENT,
        KEY_MISSING,
        ADVICE_OFF,
        /** The key may not use the model of the task, or no model of its tier. */
        NO_MODEL,
        NO_TEXT
    }

    public boolean canRun() {
        return blockedBy == null;
    }
}
