package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ChoiceKind;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import org.jspecify.annotations.Nullable;

/**
 * What is chosen for one task.
 *
 * @param tier     only with {@code preset}
 * @param provider only with {@code fixed}, as {@code model}
 * @param effort   only with {@code fixed}; {@code null} there for a model without known levels
 */
record TaskChoiceBody(
        @KeysOf(AiTask.class) String task,
        @KeysOf(ChoiceKind.class) String choice,
        @KeysOf(ModelTier.class) @Nullable String tier,
        @KeysOf(ProviderKind.class) @Nullable String provider,
        @Nullable String model,
        @KeysOf(Effort.class) @Nullable String effort) {

    static TaskChoiceBody from(AiTask task, TaskChoice choice) {
        String key = ApiKeys.of(task);
        String kind = ApiKeys.of(choice.kind());
        return switch (choice) {
            case TaskChoice.Unset _, TaskChoice.Off _ -> new TaskChoiceBody(key, kind, null, null, null, null);
            case TaskChoice.Preset preset -> new TaskChoiceBody(key, kind, ApiKeys.of(preset.tier()), null, null, null);
            case TaskChoice.Fixed fixed ->
                new TaskChoiceBody(
                        key,
                        kind,
                        null,
                        ApiKeys.of(fixed.model().provider()),
                        fixed.model().model(),
                        ApiKeys.ofNullable(fixed.effort()));
        };
    }
}
