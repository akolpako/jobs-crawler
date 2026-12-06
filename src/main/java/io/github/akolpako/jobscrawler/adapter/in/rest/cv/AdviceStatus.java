package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviceProgress;
import org.jspecify.annotations.Nullable;

/**
 * The state of the latest call and the stored result put together: a call going or failed wins over what is stored.
 *
 * @param runId  of the call going or failed, else of the call that wrote what is stored
 * @param reason only with {@code failed}
 */
record AdviceStatus(
        AdviceState state, @Nullable String runId, @Nullable String reason) {

    static AdviceStatus of(AdviceProgress progress, boolean stored, @Nullable String storedRunId) {
        return switch (progress) {
            case AdviceProgress.Running running -> new AdviceStatus(AdviceState.RUNNING, running.runId(), null);
            case AdviceProgress.Failed failed ->
                new AdviceStatus(AdviceState.FAILED, failed.runId(), ApiKeys.of(failed.reason()));
            case AdviceProgress.Idle idle ->
                new AdviceStatus(stored ? AdviceState.DONE : AdviceState.NONE, storedRunId, null);
        };
    }
}
