package io.github.akolpako.jobscrawler.domain.model;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * Which model does each AI task and who works on a stage. They belong to this machine, like the keys: no archive or
 * preset brings them.
 *
 * @param tasks   the choice of every task; one that is not given is unset when its stage needs it, and off otherwise
 * @param version {@code null} until they are saved for the first time
 */
public record AiSettings(
        Map<AiTask, TaskChoice> tasks,
        StageWorker evaluate,
        StageWorker prepare,
        ModelLimits limits,
        @Nullable Long version) {

    /** What the server reads while nothing is saved: no task has a model. */
    public static final AiSettings EMPTY =
            new AiSettings(Map.of(), StageWorker.API, StageWorker.API, ModelLimits.DEFAULT, null);

    /**
     * What the server works with while nothing is saved. {@code /api/model/settings} knows no task without a model, so
     * a key stored there works with this tier at once.
     */
    public static final AiSettings UNSAVED = preset(ModelTier.BALANCED);

    /** @throws InvalidValueException when a task its stage needs is off, or one it does not need is left unset */
    public AiSettings {
        Objects.requireNonNull(evaluate, "evaluate");
        Objects.requireNonNull(prepare, "prepare");
        Objects.requireNonNull(limits, "limits");
        Map<AiTask, TaskChoice> given = tasks;
        tasks = Collections.unmodifiableMap(new EnumMap<>(Arrays.stream(AiTask.values())
                .collect(Collectors.toMap(Function.identity(), task -> checked(task, given.get(task))))));
    }

    /** Every task on the models of one tier. */
    public static AiSettings preset(ModelTier tier) {
        TaskChoice choice = new TaskChoice.Preset(tier);
        return EMPTY.withTasks(
                Arrays.stream(AiTask.values()).collect(Collectors.toMap(Function.identity(), _ -> choice)));
    }

    public TaskChoice choice(AiTask task) {
        return Objects.requireNonNull(tasks.get(task));
    }

    public boolean isOff(AiTask task) {
        return choice(task) instanceof TaskChoice.Off;
    }

    /**
     * The provider of the settings for the pages that know one for all tasks: that of the first task with a model. A
     * task's own provider is in its {@link #choice}.
     */
    public ProviderKind provider() {
        return chosen().flatMap(choice -> choice.provider().stream())
                .findFirst()
                .orElse(TaskChoice.PRESET_PROVIDER);
    }

    /** The one tier all tasks that are not off are on; {@code null} when they are on several or on models by hand. */
    public @Nullable ModelTier tier() {
        var choices = chosen().distinct().toList();
        return choices.size() == 1 && choices.getFirst() instanceof TaskChoice.Preset preset ? preset.tier() : null;
    }

    /** The tasks that work with the provider, a preset among them; also those whose stage the agent has now. */
    public List<AiTask> tasksOf(ProviderKind provider) {
        return tasks.entrySet().stream()
                .filter(task ->
                        task.getValue().provider().filter(provider::equals).isPresent())
                .map(Map.Entry::getKey)
                .toList();
    }

    /** The same settings with no task on the provider: one that may be off is off, the others have no model. */
    public AiSettings without(ProviderKind provider) {
        Map<AiTask, TaskChoice> kept = new EnumMap<>(tasks);
        tasksOf(provider).forEach(kept::remove);
        return withTasks(kept);
    }

    public AiSettings withTasks(Map<AiTask, TaskChoice> changed) {
        return new AiSettings(changed, evaluate, prepare, limits, version);
    }

    /** The same settings with another choice of one task. */
    public AiSettings with(AiTask task, TaskChoice choice) {
        Map<AiTask, TaskChoice> changed = new EnumMap<>(tasks);
        changed.put(task, choice);
        return withTasks(changed);
    }

    public AiSettings withLimits(ModelLimits changed) {
        return new AiSettings(tasks, evaluate, prepare, changed, version);
    }

    public AiSettings withVersion(@Nullable Long changed) {
        return new AiSettings(tasks, evaluate, prepare, limits, changed);
    }

    private Stream<TaskChoice> chosen() {
        return tasks.values().stream().filter(choice -> !(choice instanceof TaskChoice.Off));
    }

    private static TaskChoice checked(AiTask task, @Nullable TaskChoice choice) {
        if (choice == null) {
            return task.optional() ? new TaskChoice.Off() : new TaskChoice.Unset();
        }
        if (choice instanceof TaskChoice.Off && !task.optional()) {
            throw new InvalidValueException(ModelRefusal.TASK_NOT_OPTIONAL.with(AiTaskName.of(task)));
        }
        if (choice instanceof TaskChoice.Unset && task.optional()) {
            throw new InvalidValueException(ModelRefusal.TASK_CHOICE_INVALID.with(AiTaskName.of(task)));
        }
        return choice;
    }
}
