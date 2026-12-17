package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCallJournal;
import java.util.ArrayList;
import java.util.List;

/** Keeps every model call recorded. */
public final class FakeModelCallJournal implements ModelCallJournal {

    private final List<ModelCall> calls = new ArrayList<>();

    @Override
    public void record(ModelCall call) {
        calls.add(call);
    }

    /** The calls recorded so far, in order. */
    public List<ModelCall> calls() {
        return List.copyOf(calls);
    }
}
