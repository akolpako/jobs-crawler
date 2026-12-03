package io.github.akolpako.jobscrawler.application.run;

import io.github.akolpako.jobscrawler.application.port.in.run.QueryRunsUseCase;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import java.util.List;
import java.util.Optional;

public class RunQueryService implements QueryRunsUseCase {

    private final RunRepository runs;

    public RunQueryService(RunRepository runs) {
        this.runs = runs;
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
}
