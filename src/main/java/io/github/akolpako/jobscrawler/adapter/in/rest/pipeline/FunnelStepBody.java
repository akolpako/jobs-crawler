package io.github.akolpako.jobscrawler.adapter.in.rest.pipeline;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Funnel;
import java.util.List;

/**
 * A step of the funnel of all time: the vacancies that reached it and the branches that stopped there. The count of a
 * step is that of the step before it less that step's branches.
 */
record FunnelStepBody(@KeysOf(Funnel.StepKey.class) String key, int count, List<FunnelBranchBody> branches) {

    static FunnelStepBody from(Funnel.Step step) {
        return new FunnelStepBody(
                ApiKeys.of(step.key()),
                step.count(),
                step.branches().stream().map(FunnelBranchBody::from).toList());
    }
}
