package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.NotFoundException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.PageResponse;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectUseCase;
import io.github.akolpako.jobscrawler.application.port.in.run.QueryRunsUseCase;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The run journal and starting a collection. */
@RestController
@RequestMapping("/api/runs")
class RunController {

    static final int PAGE_SIZE = 50;
    static final int REQUESTS_PAGE_SIZE = 100;

    private final QueryRunsUseCase runs;
    private final CollectUseCase collect;

    RunController(QueryRunsUseCase runs, CollectUseCase collect) {
        this.runs = runs;
        this.collect = collect;
    }

    /**
     * The journal, latest start first. Without {@code stage} every run; with {@code stage=collect} the starts of the
     * collector ({@link LaunchResponse}) with the runs of their sources inside; with {@code filter} or {@code rating}
     * the records of that evaluation stage.
     */
    @GetMapping
    PageResponse<?> list(
            @KeysOf(RunStage.class) @RequestParam(required = false) @Nullable String stage,
            @RequestParam(defaultValue = "0") int page) {
        Paging paging = Requests.paging(page, PAGE_SIZE);
        if (stage == null || stage.isBlank()) {
            return PageResponse.of(runs.list(paging), RunResponse::from);
        }
        RunStage only = ApiKeys.parse(RunStage.class, stage, "stage");
        if (only == RunStage.COLLECT) {
            return PageResponse.of(runs.launches(paging), LaunchResponse::from);
        }
        return PageResponse.of(runs.list(only, paging), RunResponse::from);
    }

    @GetMapping("/{id}")
    RunResponse get(@PathVariable String id) {
        return runs.find(id)
                .map(RunResponse::from)
                .orElseThrow(() -> new NotFoundException(RestRefusal.NO_RUN.with(id)));
    }

    /** What the run asked its site for, newest first, and the attempt it waits for while it goes. */
    @GetMapping("/{id}/requests")
    RunRequestsResponse requests(@PathVariable String id, @RequestParam(defaultValue = "0") int page) {
        return runs.requests(id, Requests.paging(page, REQUESTS_PAGE_SIZE))
                .map(RunRequestsResponse::from)
                .orElseThrow(() -> new NotFoundException(RestRefusal.NO_RUN.with(id)));
    }

    /**
     * Starts a collection in the background; its runs are in the journal already when this returns. Answers 409 with
     * the ids of the runs in progress when a collection is still running.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    CollectResponse start(@RequestBody(required = false) @Nullable CollectRequest request) {
        CollectCommand command = request == null ? CollectCommand.ALL : request.toCommand();
        return new CollectResponse(collect.start(command));
    }

    /**
     * Asks a start of the collector to stop, its sources not started yet included; what was collected stays. The
     * request to a site on its way is finished first, so the answer comes before the end. A second call changes
     * nothing. Answers 409 when the launch has ended.
     */
    @PostMapping("/launches/{launchId}/stop")
    @ResponseStatus(HttpStatus.ACCEPTED)
    LaunchResponse stop(@PathVariable String launchId) {
        return collect.stop(launchId)
                .map(LaunchResponse::from)
                .orElseThrow(() -> new NotFoundException(RestRefusal.NO_RUN.with(launchId)));
    }
}
