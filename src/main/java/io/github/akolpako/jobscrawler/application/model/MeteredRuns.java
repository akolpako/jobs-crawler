package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.domain.run.Run;
import java.time.Instant;
import java.util.function.Consumer;

/** The records of runs that call a model, each change on a record read again. */
public interface MeteredRuns {

    /** The time of the journal's clock. */
    Instant now();

    /** @throws IllegalStateException when the run is gone */
    Run read(String id);

    /** Changes the record read again, retrying a write that lost to another instance. */
    Run change(String id, Consumer<Run> change);
}
