package io.github.akolpako.jobscrawler.application.run;

import io.github.akolpako.jobscrawler.application.port.in.run.QueryRunsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.run.RunRequests;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

public class RunQueryService implements QueryRunsUseCase {

    private final RunRepository runs;
    private final Clock clock;

    public RunQueryService(RunRepository runs, Clock clock) {
        this.runs = runs;
        this.clock = clock;
    }

    @Override
    public ResultPage<Run> list(Paging paging) {
        return runs.findRecent(paging);
    }

    @Override
    public ResultPage<Run> list(RunStage stage, Paging paging) {
        return runs.findRecent(stage, paging);
    }

    @Override
    public ResultPage<List<Run>> launches(Paging paging) {
        return runs.findLaunches(paging);
    }

    @Override
    public Optional<Run> find(String id) {
        return runs.findById(id);
    }

    @Override
    public Optional<RunRequests> requests(String id, Paging paging) {
        return runs.findById(id)
                .map(run -> new RunRequests(run.state(), clock.instant(), newestFirst(run.requests(), paging)));
    }

    private static ResultPage<SourceRequest> newestFirst(List<SourceRequest> sent, Paging paging) {
        List<SourceRequest> items = sent.reversed().stream()
                .skip(paging.offset())
                .limit(paging.size())
                .toList();
        return new ResultPage<>(items, paging, sent.size());
    }
}
