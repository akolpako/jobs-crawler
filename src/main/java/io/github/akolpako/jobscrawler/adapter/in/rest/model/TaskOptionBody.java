package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.model.AiStage;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.SentData;
import java.util.List;

/**
 * One AI task.
 *
 * @param mayBeOff whether the user may do without it
 * @param sends    what of the user's data goes to the provider with it
 */
record TaskOptionBody(
        @KeysOf(AiTask.class) String task,
        @KeysOf(AiStage.class) String stage,
        boolean mayBeOff,
        boolean needsWebSearch,
        @KeysOf(SentData.class) List<String> sends) {

    static TaskOptionBody from(AiTask task) {
        return new TaskOptionBody(
                ApiKeys.of(task),
                ApiKeys.of(task.stage()),
                task.optional(),
                task.needsWebSearch(),
                task.sends().stream().sorted().map(ApiKeys::of).toList());
    }
}
