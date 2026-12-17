package io.github.akolpako.jobscrawler.application.evaluation.calls;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.QueryModelCallsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RunModelCalls;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCallJournal;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import java.time.Clock;
import java.util.Optional;

/** The journal of model calls as it is read. */
public class ModelCallQueryService implements QueryModelCallsUseCase {

    private final RunRepository runs;
    private final ModelCallJournal journal;
    private final Clock clock;

    public ModelCallQueryService(RunRepository runs, ModelCallJournal journal, Clock clock) {
        this.runs = runs;
        this.journal = journal;
        this.clock = clock;
    }

    @Override
    public Optional<RunModelCalls> ofRun(String runId) {
        return runs.findById(runId)
                .map(run -> journal.findByRun(runId))
                .map(recorded -> new RunModelCalls(recorded, RetryTally.of(recorded)));
    }

    @Override
    public Optional<String> answer(String runId, String callId) {
        return journal.findAnswer(runId, callId, clock.instant());
    }
}
