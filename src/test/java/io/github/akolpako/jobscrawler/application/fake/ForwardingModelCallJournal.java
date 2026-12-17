package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCallJournal;

public abstract class ForwardingModelCallJournal implements ModelCallJournal {

    private final ModelCallJournal delegate;

    protected ForwardingModelCallJournal(ModelCallJournal delegate) {
        this.delegate = delegate;
    }

    @Override
    public void record(ModelCall call) {
        delegate.record(call);
    }
}
