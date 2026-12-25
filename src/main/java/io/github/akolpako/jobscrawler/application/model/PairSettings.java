package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * The plan as a client sees it that knows only one tier or two models, and what a save of such a client does to it.
 * It shows a plan it has no words for as the two models the hard rules and the rating get, and it changes only what
 * the user changed there: a save that leaves the models as they were shown keeps the choice of every task.
 */
record PairSettings(AiSettings plan, TaskModels models) {

    /** The tasks the client calls its small model; the others are on the large one. */
    private static final Set<AiTask> SMALL =
            Set.of(AiTask.CARD_CHECK, AiTask.HARD_RULES, AiTask.REJECTION_CHECK, AiTask.TRANSLATION);

    ModelSettings shown() {
        return new ModelSettings(
                plan.provider(),
                choice(),
                !plan.isOff(AiTask.COMPANY_BRIEFS),
                !plan.isOff(AiTask.TRANSLATION),
                !plan.isOff(AiTask.CV_REVIEW) || !plan.isOff(AiTask.CV_FIT),
                plan.limits(),
                plan.version());
    }

    private ModelChoice choice() {
        AiSettings chosen = plan.withTasks(plan.tasks().entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> orBalanced(entry.getValue()))));
        ModelTier tier = chosen.tier();
        return tier == null
                ? new ModelChoice.Manual(modelOf(chosen, AiTask.HARD_RULES), modelOf(chosen, AiTask.RATING))
                : new ModelChoice.Auto(tier);
    }

    private static TaskChoice orBalanced(TaskChoice choice) {
        return choice instanceof TaskChoice.Unset ? new TaskChoice.Preset(ModelTier.BALANCED) : choice;
    }

    private String modelOf(AiSettings chosen, AiTask task) {
        return switch (models.resolve(task, chosen, ModelLists.NOT_ASKED)) {
            case TaskModel.Ready ready -> ready.model().model();
            case TaskModel.Blocked blocked -> throw new IllegalStateException(blocked.detail());
            case TaskModel.Off _ -> throw new IllegalStateException("A required task is off: " + task);
        };
    }

    /** The plan after a save of such a client. */
    AiSettings saved(ModelSettings asked) {
        ModelSettings before = shown();
        boolean sameModels = asked.choice().equals(before.choice());
        Map<AiTask, TaskChoice> changed = new EnumMap<>(AiTask.class);
        for (AiTask task : AiTask.values()) {
            boolean turnedOn = switchOf(task, asked) && !switchOf(task, before);
            changed.put(task, saved(task, asked, sameModels, turnedOn));
        }
        return new AiSettings(changed, plan.evaluate(), plan.prepare(), asked.limits(), versionOf(asked));
    }

    /** A task the client has no switch for, and one of the two it has a single switch for, stay off. */
    private TaskChoice saved(AiTask task, ModelSettings asked, boolean sameModels, boolean turnedOn) {
        TaskChoice before = plan.choice(task);
        if (!switchOf(task, asked) || before instanceof TaskChoice.Off && !turnedOn) {
            return new TaskChoice.Off();
        }
        if (sameModels && !(before instanceof TaskChoice.Off) && !(before instanceof TaskChoice.Unset)) {
            return before;
        }
        return switch (asked.choice()) {
            case ModelChoice.Auto auto -> new TaskChoice.Preset(auto.tier());
            case ModelChoice.Manual manual -> byHand(asked.provider(), task, manual);
        };
    }

    private TaskChoice byHand(ProviderKind provider, AiTask task, ModelChoice.Manual manual) {
        ModelRef model = new ModelRef(provider, SMALL.contains(task) ? manual.smallModel() : manual.largeModel());
        return new TaskChoice.Fixed(model, models.defaultEffort(model));
    }

    private static boolean switchOf(AiTask task, ModelSettings settings) {
        return switch (task) {
            case COMPANY_BRIEFS -> settings.briefs();
            case TRANSLATION -> settings.translate();
            case CV_REVIEW, CV_FIT -> settings.cvAdvice();
            case CARD_CHECK, HARD_RULES, REJECTION_CHECK, RATING -> true;
        };
    }

    /**
     * Saving a key stores the plan the client was shown before, so a client that read it then has no version yet and
     * is not late.
     */
    private @Nullable Long versionOf(ModelSettings asked) {
        boolean untouched = plan.withVersion(null).equals(AiSettings.UNSAVED);
        return asked.version() == null && untouched ? plan.version() : asked.version();
    }
}
