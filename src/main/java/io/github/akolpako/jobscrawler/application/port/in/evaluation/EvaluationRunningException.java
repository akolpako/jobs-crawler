package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.shared.RequestRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;
import java.util.List;

/** A run of the built-in evaluation goes, or its lock is held, as by an import of a full archive. */
public class EvaluationRunningException extends LocalizedException {

    private final List<String> runIds;

    public EvaluationRunningException(List<String> runIds) {
        super(RequestRefusal.EVALUATION_RUNNING.with(String.join(", ", runIds)), null);
        this.runIds = List.copyOf(runIds);
    }

    /** The runs of the built-in evaluation still going; empty when only the lock is held. */
    public List<String> runIds() {
        return runIds;
    }
}
