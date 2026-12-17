package io.github.akolpako.jobscrawler.application.port.out.evaluation;

/** The journal of the calls a run of the built-in evaluation made to a model: what each was asked and how it ended. */
public interface ModelCallJournal {

    /** Keeps the call; its answer only when the call carries one. */
    void record(ModelCall call);
}
