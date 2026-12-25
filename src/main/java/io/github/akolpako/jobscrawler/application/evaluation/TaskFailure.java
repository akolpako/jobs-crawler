package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.Locale;

/** A provider gave no answer to a task the run does not go on without; the message names both. */
final class TaskFailure extends ProviderException {

    TaskFailure(AiTask task, ProviderKind provider, ProviderException cause) {
        super(cause.failure(), line(task, provider, String.valueOf(cause.getMessage())), cause);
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
