package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TaskProblem;
import io.github.akolpako.jobscrawler.domain.run.RunTask;
import org.jspecify.annotations.Nullable;

/**
 * What one task of a run works with: a model, or the problem that left it without one.
 *
 * @param provider  {@code null} with a {@code problem}, as {@code model}
 * @param effort    the level {@code model} works at; {@code null} when it has none, and for older runs
 * @param fallback  whether the tier gave another model than the first of its list
 * @param insteadOf the first model of the tier's list that {@code model} stands in for; {@code null} when it stands in
 *     for none, and for runs before the server kept it
 * @param problem   why the run goes without the task; {@code null} when it has a model
 */
record RunTaskBody(
        @KeysOf(AiTask.class) String task,
        @KeysOf(ProviderKind.class) @Nullable String provider,
        @Nullable String model,
        @KeysOf(Effort.class) @Nullable String effort,
        boolean fallback,
        @Nullable String insteadOf,
        @KeysOf(TaskProblem.class) @Nullable String problem) {

    static RunTaskBody from(RunTask task) {
        return switch (task) {
            case RunTask.Chosen chosen ->
                new RunTaskBody(
                        ApiKeys.of(chosen.task()),
                        ApiKeys.of(chosen.model().provider()),
                        chosen.model().model(),
                        ApiKeys.ofNullable(chosen.effort()),
                        chosen.fallback(),
                        chosen.insteadOf(),
                        null);
            case RunTask.Blocked blocked ->
                new RunTaskBody(
                        ApiKeys.of(blocked.task()), null, null, null, false, null, ApiKeys.of(blocked.problem()));
        };
    }
}
