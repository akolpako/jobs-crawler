package io.github.akolpako.jobscrawler.domain.fixture;

import static io.github.akolpako.jobscrawler.domain.fixture.ModelRefFixture.anthropic;

import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.TaskProblem;
import io.github.akolpako.jobscrawler.domain.run.RunTask;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * What the tasks of a run of the built-in evaluation work with, in the order a run settles them: by default the hard
 * rules and their check with Haiku 5.5 and the rating with Sonnet 5.5, the first models of the tier balanced, and
 * neither briefs nor a translation.
 */
public final class RunTasksFixture {

    private static final List<AiTask> ORDER = List.of(
            AiTask.HARD_RULES, AiTask.REJECTION_CHECK, AiTask.RATING, AiTask.COMPANY_BRIEFS, AiTask.TRANSLATION);

    private final Map<AiTask, RunTask> tasks = new EnumMap<>(AiTask.class);
    private boolean efforts = true;

    private RunTasksFixture() {
        withFilter(ModelTableFixture.HAIKU);
        with(AiTask.RATING, ModelTableFixture.SONNET);
    }

    public static RunTasksFixture create() {
        return new RunTasksFixture();
    }

    /** The model of the hard rules and of the check of their rejections. */
    public RunTasksFixture withFilter(String model) {
        return with(AiTask.HARD_RULES, model).with(AiTask.REJECTION_CHECK, model);
    }

    /** As {@link #withFilter(String)}, with a model that stands in for {@code insteadOf}. */
    public RunTasksFixture withFilter(String model, String insteadOf) {
        return with(AiTask.HARD_RULES, model, insteadOf).with(AiTask.REJECTION_CHECK, model, insteadOf);
    }

    public RunTasksFixture with(AiTask task, String model) {
        return with(new RunTask.Chosen(task, anthropic(model), ModelTableFixture.effortOf(model), null));
    }

    /** A model that stands in for {@code insteadOf}, the first of the tier's list. */
    public RunTasksFixture with(AiTask task, String model, String insteadOf) {
        return with(new RunTask.Chosen(task, anthropic(model), ModelTableFixture.effortOf(model), insteadOf));
    }

    /** A model that stands in for another one, which records of older versions do not name. */
    public RunTasksFixture withFallback(AiTask task, String model) {
        return with(new RunTask.Chosen(task, anthropic(model), ModelTableFixture.effortOf(model), null, true));
    }

    public RunTasksFixture withProblem(AiTask task, TaskProblem problem) {
        return with(new RunTask.Blocked(task, problem));
    }

    private RunTasksFixture with(RunTask task) {
        tasks.put(task.task(), task);
        return this;
    }

    /** As a record tells it that was stored before runs named the effort. */
    public RunTasksFixture withoutEfforts() {
        efforts = false;
        return this;
    }

    public List<RunTask> build() {
        return ORDER.stream()
                .filter(tasks::containsKey)
                .map(tasks::get)
                .map(task -> efforts ? task : withoutEffort(task))
                .toList();
    }

    private static RunTask withoutEffort(RunTask task) {
        return switch (task) {
            case RunTask.Chosen chosen ->
                new RunTask.Chosen(chosen.task(), chosen.model(), null, chosen.insteadOf(), chosen.fallback());
            case RunTask.Blocked blocked -> blocked;
        };
    }
}
