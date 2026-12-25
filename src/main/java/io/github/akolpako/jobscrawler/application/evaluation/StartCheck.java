package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.model.ModelLists;
import io.github.akolpako.jobscrawler.application.model.TaskModel;
import io.github.akolpako.jobscrawler.application.model.TaskModels;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiStage;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.StageWorker;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import java.util.Arrays;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

/** Finds what keeps a run of the built-in evaluation from starting, without asking a provider. */
record StartCheck(ModelAccess models) {

    /** @param nothingWaits asked last, and only when nothing else is in the way */
    Optional<StartObstacle> obstacle(AiSettings settings, BooleanSupplier nothingWaits) {
        if (settings.evaluate() == StageWorker.AGENT) {
            return Optional.of(new StartObstacle.ByAgent());
        }
        return keyMissing(settings)
                .or(() -> withoutModel(settings))
                .or(() -> unpriced(settings))
                .or(() ->
                        nothingWaits.getAsBoolean() ? Optional.of(new StartObstacle.NothingWaits()) : Optional.empty());
    }

    private Optional<StartObstacle> keyMissing(AiSettings settings) {
        return evaluateTasks()
                .filter(BuiltInRun::endsTheRun)
                .flatMap(task -> settings.choice(task).provider().stream())
                .filter(provider -> models.keys().find(provider).isEmpty())
                .findFirst()
                .map(StartObstacle.KeyMissing::new);
    }

    private static Optional<StartObstacle> withoutModel(AiSettings settings) {
        return evaluateTasks()
                .filter(task -> settings.choice(task) instanceof TaskChoice.Unset)
                .findFirst()
                .map(StartObstacle.TaskWithoutModel::new);
    }

    /**
     * A model chosen by hand for any task of the run the server has no price of, while the run has a limit by money:
     * one call without a price leaves the spend of the whole run unknown. A tier picks only priced models.
     */
    private Optional<StartObstacle> unpriced(AiSettings settings) {
        TaskModels tasks = models.tasks();
        return evaluateTasks()
                .map(task -> tasks.resolve(task, settings, ModelLists.NOT_ASKED))
                .filter(TaskModel.Ready.class::isInstance)
                .map(found -> ((TaskModel.Ready) found).model())
                .filter(model -> !tasks.keepsTo(settings.limits(), model))
                .findFirst()
                .map(StartObstacle.Unpriced::new);
    }

    private static Stream<AiTask> evaluateTasks() {
        return Arrays.stream(AiTask.values()).filter(task -> task.stage() == AiStage.EVALUATE);
    }
}
