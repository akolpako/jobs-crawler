package io.github.akolpako.jobscrawler.adapter.in.rest.pipeline;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Funnel;

/**
 * Vacancies that stopped at a step; {@code count} is 0 when none did.
 *
 * @param waiting the vacancies are still on their way (waiting for the text, the evaluation, the user or the
 *                application); otherwise they are out
 */
record FunnelBranchBody(@KeysOf(Funnel.BranchKey.class) String key, int count, boolean waiting) {

    static FunnelBranchBody from(Funnel.Branch branch) {
        return new FunnelBranchBody(
                ApiKeys.of(branch.key()), branch.count(), branch.key().waiting());
    }
}
