package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** The journal of the calls a run of the built-in evaluation made to a model: what each was asked and how it ended. */
public interface ModelCallJournal {

    /** Keeps the call; its answer only when the call carries one. */
    void record(ModelCall call);

    /** The calls of the run, earliest first; empty when the journal holds none of it. */
    List<RecordedCall> findByRun(String runId);

    /** The answer of a call of the run; empty when the run has no such call or no answer of it is kept at {@code at}. */
    Optional<String> findAnswer(String runId, String callId, Instant at);
}
