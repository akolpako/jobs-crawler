package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ChoiceKind;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import org.jspecify.annotations.Nullable;

/**
 * What to choose for one task. Fields are {@code @Nullable} because a request body may omit them.
 *
 * @param tier     required with {@code preset}, absent otherwise
 * @param provider required with {@code fixed}, absent otherwise
 * @param model    required with {@code fixed}, absent otherwise
 * @param effort   only with {@code fixed}; absent, the default level of the model is stored
 */
record TaskChoiceRequest(
        @KeysOf(AiTask.class) @Nullable String task,
        @KeysOf(ChoiceKind.class) @Nullable String choice,
        @KeysOf(ModelTier.class) @Nullable String tier,
        @KeysOf(ProviderKind.class) @Nullable String provider,
        @Nullable String model,
        @KeysOf(Effort.class) @Nullable String effort) {

    AiTask toTask() {
        return ApiKeys.parse(AiTask.class, Requests.required(task, "tasks.task"), "tasks.task");
    }

    TaskChoice toChoice() {
        ChoiceKind kind = ApiKeys.parse(ChoiceKind.class, Requests.required(choice, "tasks.choice"), "tasks.choice");
        return TaskChoice.of(
                toTask(),
                kind,
                parse(ModelTier.class, tier, "tasks.tier"),
                modelRef(),
                parse(Effort.class, effort, "tasks.effort"));
    }

    /** {@code null} unless both parts are given. A half is refused as a missing value of the other. */
    private @Nullable ModelRef modelRef() {
        if (provider == null && model == null) {
            return null;
        }
        return new ModelRef(
                ApiKeys.parse(ProviderKind.class, Requests.required(provider, "tasks.provider"), "tasks.provider"),
                Requests.required(model, "tasks.model"));
    }

    private static <E extends Enum<E>> @Nullable E parse(Class<E> type, @Nullable String key, String field) {
        return key == null ? null : ApiKeys.parse(type, key, field);
    }
}
