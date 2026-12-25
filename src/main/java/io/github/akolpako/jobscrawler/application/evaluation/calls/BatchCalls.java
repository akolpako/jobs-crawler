package io.github.akolpako.jobscrawler.application.evaluation.calls;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallCause;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * The calls of a step on one batch, numbered from 1. A step tells it of each call: when it is made, what came back,
 * and then what the server took of the answer, or that it brought none. Nothing here throws.
 */
public final class BatchCalls {

    private final ModelCallRecorder recorder;
    private final CallOrigin origin;
    private final AtomicInteger attempts;
    private int attempt;
    private CallCause cause;
    private CallCause next;
    private @Nullable ModelCorrection correction;
    private List<String> asked = List.of();
    private Instant started;
    private @Nullable CallReply reply;

    BatchCalls(ModelCallRecorder recorder, CallOrigin origin) {
        this(recorder, origin, new AtomicInteger(), CallCause.FIRST);
    }

    private BatchCalls(ModelCallRecorder recorder, CallOrigin origin, AtomicInteger attempts, CallCause first) {
        this.recorder = recorder;
        this.origin = origin;
        this.attempts = attempts;
        this.cause = first;
        this.next = first;
        this.started = recorder.now();
    }

    /**
     * The calls that check the rejections of the call just answered. They are numbered on with those of the batch and
     * leave the answered call open, so what the server took of it can follow the check.
     *
     * @param target the model that checks
     */
    public BatchCalls rejectionCheck(ModelTarget target) {
        return new BatchCalls(recorder, origin.askedOf(target), attempts, CallCause.REJECTION_CHECK);
    }

    /**
     * A call is made.
     *
     * @param corrections what the server asked the model to fix so far; the call is about the last one
     * @param asked       the vacancies still open
     */
    public void asking(List<ModelCorrection> corrections, List<String> asked) {
        attempt = attempts.incrementAndGet();
        this.cause = next;
        this.correction = corrections.isEmpty() ? null : corrections.getLast();
        this.asked = List.copyOf(asked);
        this.started = recorder.now();
        this.reply = null;
    }

    /** The call brought an answer; what the server takes of it follows. */
    public void replied(TokenUsage usage, @Nullable String stopReason, String answer, @Nullable BigDecimal cost) {
        reply = new CallReply(Duration.between(started, recorder.now()), usage, cost, stopReason, answer);
    }

    /**
     * What the server took of the answer, from the vacancies asked; the answer is kept only when the server left
     * something of it. A next call corrects this one.
     */
    public void taken(Function<List<String>, CallOutcome> outcome) {
        record(outcome, CallCause.CORRECTION);
    }

    /** What a check of rejections took of the answer, as {@link #taken}; a next call checks the rest again. */
    public void checked(Function<List<String>, CallOutcome> outcome) {
        record(outcome, CallCause.REJECTION_CHECK);
    }

    /** The answer was set aside because a brief found a red flag; the next call rates again. */
    public void setAside(Function<List<String>, CallOutcome> outcome) {
        record(outcome, CallCause.RED_FLAG);
    }

    private void record(Function<List<String>, CallOutcome> outcome, CallCause then) {
        next = then;
        CallReply answered = reply;
        if (answered == null) {
            return;
        }
        List<String> open = asked;
        recorder.record(() -> {
            CallOutcome taken = outcome.apply(open);
            return call(answered, null, taken, taken.refusedAny() ? answered.answer() : null);
        });
    }

    /** The call brought no answer. */
    public void failed(ProviderFailure failure) {
        CallReply none = new CallReply(Duration.between(started, recorder.now()), TokenUsage.NONE, null, null, "");
        recorder.record(() -> call(none, failure, CallOutcome.unanswered(asked), null));
    }

    private ModelCall call(
            CallReply answered, @Nullable ProviderFailure failure, CallOutcome outcome, @Nullable String answer) {
        return new ModelCall(
                origin.runId(),
                origin.stage(),
                origin.batchId(),
                attempt,
                cause,
                started,
                answered.duration(),
                origin.provider(),
                origin.model(),
                origin.effort(),
                answered.usage(),
                answered.costUsd(),
                answered.stopReason(),
                failure,
                outcome,
                correction,
                answer);
    }
}
