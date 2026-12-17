package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import java.util.Optional;

/** Reads the journal of the calls the runs of the built-in evaluation made to a model. */
public interface QueryModelCallsUseCase {

    /** The calls of the run; empty when there is no such run. A run the journal holds nothing of has no calls. */
    Optional<RunModelCalls> ofRun(String runId);

    /** The answer of a call of the run, as the model gave it; empty when none is kept (any more). */
    Optional<String> answer(String runId, String callId);
}
