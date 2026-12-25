package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** A provider gave no answer to a task the run does not go on without; the message names both. */
final class TaskFailure extends ProviderException {

    private final AiTask task;
    private final ProviderKind provider;
    private final @Nullable String model;

    /** @param model the id of the model asked; {@code null} when the provider failed before a model was chosen */
    TaskFailure(AiTask task, ProviderKind provider, @Nullable String model, ProviderException cause) {
        super(cause.failure(), line(task, provider, String.valueOf(cause.getMessage())), cause);
        this.task = task;
        this.provider = provider;
        this.model = model;
    }

    AiTask task() {
        return task;
    }

    ProviderKind provider() {
        return provider;
    }

    @Nullable
    String model() {
        return model;
    }

    /** A line for the journal of a run, English. */
    static String line(AiTask task, ProviderKind provider, String problem) {
        return "Task " + nameOf(task) + ", " + provider.display() + ": " + problem;
    }

    /** The line of an optional task the run goes on without. */
    static String off(AiTask task, String problem) {
        return "Task " + nameOf(task) + " is off for the rest of the run: " + problem;
    }

    private static String nameOf(AiTask task) {
        return task.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }
}
