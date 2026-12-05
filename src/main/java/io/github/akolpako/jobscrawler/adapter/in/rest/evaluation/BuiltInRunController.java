package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.rest.run.RunResponse;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.NotFoundException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RunBuiltInEvaluationUseCase;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Starting and stopping the built-in evaluation; its runs are read from the journal ({@code /api/runs}). */
@RestController
@RequestMapping("/api/evaluation/runs")
class BuiltInRunController {

    private final RunBuiltInEvaluationUseCase builtIn;

    BuiltInRunController(RunBuiltInEvaluationUseCase builtIn) {
        this.builtIn = builtIn;
    }

    /**
     * Starts a run in the background; it is in the journal already when this returns. Answers 409 with the ids of the
     * runs going when one goes or an import holds the evaluation, 409 when nothing waits, and 400 without a key or
     * with a model chosen by hand that has no price while the run has a limit by money.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    BuiltInStartResponse start() {
        return new BuiltInStartResponse(builtIn.start());
    }

    /** Asks the run to stop: it ends after the call to the provider in progress. 409 when it is over. */
    @PostMapping("/{id}/stop")
    @ResponseStatus(HttpStatus.ACCEPTED)
    RunResponse stop(@PathVariable String id) {
        return builtIn.stop(id)
                .map(RunResponse::from)
                .orElseThrow(() -> new NotFoundException(RestRefusal.NO_RUN.with(id)));
    }
}
