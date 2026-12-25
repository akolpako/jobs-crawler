package io.github.akolpako.jobscrawler.application.evaluation.calls;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCallJournal;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import java.time.Clock;
import java.time.Instant;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Writes the calls of one run to the journal. The journal only tells about the run: a write that fails is logged and
 * the run goes on as without it.
 */
public final class ModelCallRecorder {

    private static final Logger log = LoggerFactory.getLogger(ModelCallRecorder.class);

    private final String runId;
    private final ModelCallJournal journal;
    private final Clock clock;

    public ModelCallRecorder(String runId, ModelCallJournal journal, Clock clock) {
        this.runId = runId;
        this.journal = journal;
        this.clock = clock;
    }

    /** The calls on one batch; the provider and the model are taken from the target, its key is not. */
    public BatchCalls batch(EvaluationStage stage, String batchId, ModelTarget target) {
        return new BatchCalls(
                this, new CallOrigin(runId, stage, batchId, target.provider(), target.model(), target.effort()));
    }

    Instant now() {
        return clock.instant();
    }

    /** Writes the call; building it is part of the write, so nothing of it reaches the run. */
    void record(Supplier<ModelCall> call) {
        try {
            journal.record(call.get());
        } catch (RuntimeException e) {
            log.warn("A call of the run {} is not in the journal of model calls", runId, e);
        }
    }
}
