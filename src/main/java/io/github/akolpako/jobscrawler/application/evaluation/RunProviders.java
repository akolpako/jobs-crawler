package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.model.ModelLists;
import io.github.akolpako.jobscrawler.application.model.TaskModel;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiStage;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TaskProblem;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The providers of one run: their keys as they were at its start, and the models they give those keys, asked for once
 * each. An object of one run, used by its thread only.
 */
final class RunProviders {

    private final ModelAccess models;
    private final EvaluationModel model;
    private final Map<ProviderKind, ProviderAccess> access = new EnumMap<>(ProviderKind.class);
    private final Map<ProviderKind, Answer> answers = new EnumMap<>(ProviderKind.class);

    /** Takes the keys of the providers the tasks of the evaluation are on. */
    RunProviders(ModelAccess models, EvaluationModel model, AiSettings settings) {
        this.models = models;
        this.model = model;
        Arrays.stream(AiTask.values())
                .filter(task -> task.stage() == AiStage.EVALUATE)
                .flatMap(task -> settings.choice(task).provider().stream())
                .distinct()
                .forEach(provider -> models.keys()
                        .find(provider)
                        .map(ModelKey::access)
                        .ifPresent(found -> access.put(provider, found)));
    }

    /**
     * The model of a task on the list its provider gives now.
     *
     * @throws TaskFailure when the provider could not be asked and the run does not go on without the task
     */
    TaskModel resolve(AiTask task, AiSettings settings) {
        Optional<ProviderKind> provider = settings.choice(task).provider();
        if (provider.isEmpty()) {
            return models.tasks().resolve(task, settings, ModelLists.NOT_ASKED);
        }
        return switch (answers.computeIfAbsent(provider.get(), this::ask)) {
            case Answer.Listed listed -> models.tasks().resolve(task, settings, listed.lists());
            case Answer.NoKey _ ->
                new TaskModel.Blocked(
                        task,
                        TaskProblem.MODEL_UNAVAILABLE,
                        "No key of " + provider.get().display() + " is stored");
            case Answer.Failed failed -> {
                if (BuiltInRun.endsTheRun(task)) {
                    throw new TaskFailure(task, provider.get(), null, failed.cause());
                }
                yield new TaskModel.Blocked(
                        task,
                        TaskProblem.MODEL_UNAVAILABLE,
                        String.valueOf(failed.cause().getMessage()));
            }
        };
    }

    ModelTarget target(TaskModel.Ready task, CallCancel cancel) {
        ProviderAccess opened =
                Objects.requireNonNull(access.get(task.model().provider()), "a task without a key is not ready");
        return models.tasks().target(task, opened, cancel);
    }

    private Answer ask(ProviderKind provider) {
        ProviderAccess opened = access.get(provider);
        if (opened == null) {
            return new Answer.NoKey();
        }
        try {
            return new Answer.Listed(ModelLists.of(
                    provider, models.keyModels().refreshModels(provider, opened), model.searchesWeb(provider)));
        } catch (ProviderException e) {
            return new Answer.Failed(e);
        }
    }

    private sealed interface Answer {

        record Listed(ModelLists lists) implements Answer {}

        record NoKey() implements Answer {}

        record Failed(ProviderException cause) implements Answer {}
    }
}
