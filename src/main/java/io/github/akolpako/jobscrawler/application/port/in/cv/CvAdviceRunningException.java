package io.github.akolpako.jobscrawler.application.port.in.cv;

import io.github.akolpako.jobscrawler.domain.cv.CvRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;
import java.util.List;

/** A call for recommendations on the same target goes already. */
public class CvAdviceRunningException extends LocalizedException {

    private final List<String> runIds;

    public CvAdviceRunningException(List<String> runIds) {
        super(CvRefusal.ADVICE_RUNNING.with(String.join(", ", runIds)), null);
        this.runIds = List.copyOf(runIds);
    }

    /** The calls of the target still going; empty when only the lock is held. */
    public List<String> runIds() {
        return runIds;
    }
}
