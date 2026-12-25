package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.model.CostUnit;
import io.github.akolpako.jobscrawler.application.port.in.model.TaskOption;
import io.github.akolpako.jobscrawler.domain.model.AiStage;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.SentData;
import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One AI task.
 *
 * @param mayBeOff whether the user may do without it
 * @param sends    what of the user's data goes to the provider with it
 * @param costPer    what the costs of the models, or {@code stopsAtUsd}, are for; {@code null} when the server has no
 *                   figure for the task
 * @param stopsAtUsd dollars after which the task makes no further call; {@code null} when it has no such limit
 */
record TaskOptionBody(
        @KeysOf(AiTask.class) String task,
        @KeysOf(AiStage.class) String stage,
        boolean mayBeOff,
        boolean needsWebSearch,
        @KeysOf(SentData.class) List<String> sends,
        @KeysOf(CostUnit.class) @Nullable String costPer,
        @Nullable BigDecimal stopsAtUsd) {

    static TaskOptionBody from(TaskOption option) {
        AiTask task = option.task();
        return new TaskOptionBody(
                ApiKeys.of(task),
                ApiKeys.of(task.stage()),
                task.optional(),
                task.needsWebSearch(),
                task.sends().stream().sorted().map(ApiKeys::of).toList(),
                ApiKeys.ofNullable(option.costPer()),
                option.stopsAtUsd());
    }
}
