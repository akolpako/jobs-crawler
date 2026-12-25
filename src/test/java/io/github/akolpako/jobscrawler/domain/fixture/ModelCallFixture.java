package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallCause;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.PlacesOutcome;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The first call of batch {@code batch-1} of the filter of run {@code run-1}: Haiku answered about {@code vacancy-1}
 * in three seconds and the answer was taken whole, so none is kept.
 */
public final class ModelCallFixture {

    private String runId = "run-1";
    private EvaluationStage stage = EvaluationStage.FILTER;
    private String batchId = "batch-1";
    private int attempt = 1;
    private CallCause cause = CallCause.FIRST;
    private Instant at = Instant.parse("2026-11-14T08:00:00Z");
    private TokenUsage usage = new TokenUsage(1_000, 200, 0, 0, 0);
    private @Nullable BigDecimal costUsd = new BigDecimal("0.0002");
    private @Nullable String stopReason = "end_turn";
    private @Nullable ProviderFailure failure;
    private CallOutcome outcome = new CallOutcome(
            List.of("vacancy-1"), 1, List.of("vacancy-1"), List.of(), List.of(), List.of(), PlacesOutcome.NONE);
    private @Nullable ModelCorrection correction;
    private @Nullable String answer;

    private ModelCallFixture() {}

    public static ModelCallFixture create() {
        return new ModelCallFixture();
    }

    public ModelCallFixture withRunId(String runId) {
        this.runId = runId;
        return this;
    }

    public ModelCallFixture withStage(EvaluationStage stage) {
        this.stage = stage;
        return this;
    }

    public ModelCallFixture withBatchId(String batchId) {
        this.batchId = batchId;
        return this;
    }

    public ModelCallFixture withAttempt(int attempt, CallCause cause) {
        this.attempt = attempt;
        this.cause = cause;
        return this;
    }

    public ModelCallFixture at(Instant at) {
        this.at = at;
        return this;
    }

    public ModelCallFixture withUsage(TokenUsage usage, @Nullable String costUsd) {
        this.usage = usage;
        this.costUsd = costUsd == null ? null : new BigDecimal(costUsd);
        return this;
    }

    /** No answer came: no tokens, no price, no stop reason, and {@code vacancy-1} still open. */
    public ModelCallFixture failed(ProviderFailure failure) {
        this.failure = failure;
        this.usage = TokenUsage.NONE;
        this.costUsd = null;
        this.stopReason = null;
        this.outcome = CallOutcome.unanswered(List.of("vacancy-1"));
        return this;
    }

    public ModelCallFixture withOutcome(CallOutcome outcome) {
        this.outcome = outcome;
        return this;
    }

    public ModelCallFixture withCorrection(ModelCorrection correction) {
        this.correction = correction;
        return this;
    }

    public ModelCallFixture withAnswer(String answer) {
        this.answer = answer;
        return this;
    }

    public ModelCall build() {
        return new ModelCall(
                runId,
                stage,
                batchId,
                attempt,
                cause,
                at,
                Duration.ofSeconds(3),
                ProviderKind.ANTHROPIC,
                ModelTableFixture.HAIKU,
                Effort.MEDIUM,
                usage,
                costUsd,
                stopReason,
                failure,
                outcome,
                correction,
                answer);
    }
}
