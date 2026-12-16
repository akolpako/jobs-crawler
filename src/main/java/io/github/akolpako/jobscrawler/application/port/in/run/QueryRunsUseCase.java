package io.github.akolpako.jobscrawler.application.port.in.run;

import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import java.util.List;
import java.util.Optional;

/** Reads the run journal. */
public interface QueryRunsUseCase {

    /** Every run, latest start first. */
    ResultPage<Run> list(Paging paging);

    /** The runs of one stage, latest start first. */
    ResultPage<Run> list(RunStage stage, Paging paging);

    /**
     * Collections by start of the collector, latest first: the runs of the sources of one start, ordered by source. A
     * run stored before launches existed is a start of its own.
     */
    ResultPage<List<Run>> launches(Paging paging);

    Optional<Run> find(String id);

    /** A page of the requests the run sent, newest first; empty when there is no such run. */
    Optional<RunRequests> requests(String id, Paging paging);
}
