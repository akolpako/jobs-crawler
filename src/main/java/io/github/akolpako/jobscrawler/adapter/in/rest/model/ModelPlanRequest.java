package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.AiTaskName;
import io.github.akolpako.jobscrawler.domain.model.ModelRefusal;
import io.github.akolpako.jobscrawler.domain.model.StageWorker;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The plan to save, as a whole. Fields are {@code @Nullable} because a request body may omit them; {@link #toDomain}
 * rejects a missing one.
 *
 * @param tasks   every task exactly once
 * @param version the version read; {@code null} when nothing was stored. A save with another one is refused with 409
 */
record ModelPlanRequest(
        @Nullable List<TaskChoiceRequest> tasks,
        @KeysOf(StageWorker.class) @Nullable String evaluate,
        @KeysOf(StageWorker.class) @Nullable String prepare,
        @Nullable ModelLimitsRequest limits,
        @Nullable Long version) {

    AiSettings toDomain() {
        return new AiSettings(
                choices(),
                ApiKeys.parse(StageWorker.class, Requests.required(evaluate, "evaluate"), "evaluate"),
                ApiKeys.parse(StageWorker.class, Requests.required(prepare, "prepare"), "prepare"),
                Requests.required(limits, "limits").toDomain(),
                version);
    }

    private Map<AiTask, TaskChoice> choices() {
        Map<AiTask, TaskChoice> choices = new EnumMap<>(AiTask.class);
        for (TaskChoiceRequest asked : Requests.required(tasks, "tasks")) {
            AiTask task = asked.toTask();
            if (choices.put(task, asked.toChoice()) != null) {
                throw new InvalidValueException(ModelRefusal.TASK_CHOICE_INVALID.with(AiTaskName.of(task)));
            }
        }
        for (AiTask task : AiTask.values()) {
            if (!choices.containsKey(task)) {
                throw new InvalidValueException(ModelRefusal.TASK_CHOICE_INVALID.with(AiTaskName.of(task)));
            }
        }
        return choices;
    }
}
