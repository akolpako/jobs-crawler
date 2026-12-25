package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * One call of a run of the built-in evaluation to a model on a batch. It names the provider and the model, never the
 * key.
 *
 * @param attempt    the number of the call on its batch, from 1
 * @param at         when the call was made
 * @param effort     {@code null} when the server knows no levels of the model, and in calls written before it was kept
 * @param costUsd    {@code null} when the model has no price
 * @param stopReason as the provider gave it; {@code null} when the call brought no answer or the provider gave none
 * @param failure    why the call brought no answer; {@code null} when it brought one
 * @param correction what the server asked the model to fix in this call; {@code null} on a call that fixes nothing
 * @param answer     the answer as the model gave it, kept only when the server left something of it untaken;
 *                   {@code null} otherwise
 */
public record ModelCall(
        String runId,
        EvaluationStage stage,
        String batchId,
        int attempt,
        CallCause cause,
        Instant at,
        Duration duration,
        ProviderKind provider,
        String model,
        @Nullable Effort effort,
        TokenUsage usage,
        @Nullable BigDecimal costUsd,
        @Nullable String stopReason,
        @Nullable ProviderFailure failure,
        CallOutcome outcome,
        @Nullable ModelCorrection correction,
        @Nullable String answer) {

    public ModelCall {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(stage, "stage");
        Objects.requireNonNull(batchId, "batchId");
        if (attempt < 1) {
            throw new IllegalArgumentException("attempt " + attempt);
        }
        Objects.requireNonNull(cause, "cause");
        Objects.requireNonNull(at, "at");
        Objects.requireNonNull(duration, "duration");
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(usage, "usage");
        Objects.requireNonNull(outcome, "outcome");
    }
}
