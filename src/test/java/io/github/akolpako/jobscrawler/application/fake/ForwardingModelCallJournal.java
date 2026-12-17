package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCallJournal;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RecordedCall;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public abstract class ForwardingModelCallJournal implements ModelCallJournal {

    private final ModelCallJournal delegate;

    protected ForwardingModelCallJournal(ModelCallJournal delegate) {
        this.delegate = delegate;
    }

    @Override
    public void record(ModelCall call) {
        delegate.record(call);
    }

    @Override
    public List<RecordedCall> findByRun(String runId) {
        return delegate.findByRun(runId);
    }

    @Override
    public Optional<String> findAnswer(String runId, String callId, Instant at) {
        return delegate.findAnswer(runId, callId, at);
    }
}
