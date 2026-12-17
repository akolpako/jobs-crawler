package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.RunModelCalls;
import java.util.List;

/**
 * The model calls of one run.
 *
 * @param calls   earliest first
 * @param retries the calls that asked again, by stage and reason; a call with several reasons counts under each, so
 *                the sums over the reasons can exceed those of the calls
 */
record ModelCallsResponse(List<ModelCallBody> calls, List<RetryBody> retries) {

    static ModelCallsResponse from(RunModelCalls run) {
        return new ModelCallsResponse(
                run.calls().stream().map(ModelCallBody::from).toList(),
                run.retries().stream().map(RetryBody::from).toList());
    }
}
