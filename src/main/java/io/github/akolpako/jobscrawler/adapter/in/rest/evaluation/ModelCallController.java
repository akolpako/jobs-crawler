package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.NotFoundException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.QueryModelCallsUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** What the built-in evaluation asked the model in a run and what came of each call. */
@RestController
@RequestMapping("/api/runs/{id}/model-calls")
class ModelCallController {

    private final QueryModelCallsUseCase calls;

    ModelCallController(QueryModelCallsUseCase calls) {
        this.calls = calls;
    }

    /**
     * The calls of the run, earliest first, and what it spent on asking again. Both lists are empty for a run without a
     * journal: one of another stage, of an agent, or older than the journal. 404 for an unknown run.
     */
    @GetMapping
    ModelCallsResponse list(@PathVariable String id) {
        return calls.ofRun(id)
                .map(ModelCallsResponse::from)
                .orElseThrow(() -> new NotFoundException(RestRefusal.NO_RUN.with(id)));
    }

    /**
     * The answer of a call, kept when the server did not take all of it. 404 when none is kept: it was taken whole, its
     * time ran out, or the run has no such call.
     */
    @GetMapping("/{callId}/answer")
    ModelAnswerResponse answer(@PathVariable String id, @PathVariable String callId) {
        return calls.answer(id, callId)
                .map(ModelAnswerResponse::new)
                .orElseThrow(() -> new NotFoundException(ModelCallRefusal.ANSWER_GONE.with()));
    }
}
