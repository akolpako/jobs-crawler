package io.github.akolpako.jobscrawler.domain.model;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** What the user decided for one AI task. */
public sealed interface TaskChoice {

    /** The provider the presets of the server pick from. */
    ProviderKind PRESET_PROVIDER = ProviderKind.ANTHROPIC;

    /** The provider the task goes to; empty while it has no model. */
    default Optional<ProviderKind> provider() {
        return switch (this) {
            case Unset _, Off _ -> Optional.empty();
            case Preset _ -> Optional.of(PRESET_PROVIDER);
            case Fixed fixed -> Optional.of(fixed.model().provider());
        };
    }

    default ChoiceKind kind() {
        return switch (this) {
            case Unset _ -> ChoiceKind.UNSET;
            case Off _ -> ChoiceKind.OFF;
            case Preset _ -> ChoiceKind.PRESET;
            case Fixed _ -> ChoiceKind.FIXED;
        };
    }

    /**
     * A choice from its flat form.
     *
     * @throws InvalidValueException when a value the kind needs is missing or one it does not take is given
     */
    static TaskChoice of(
            AiTask task, ChoiceKind kind, @Nullable ModelTier tier, @Nullable ModelRef model, @Nullable Effort effort) {
        TaskChoice choice = switch (kind) {
            case UNSET -> new Unset();
            case OFF -> new Off();
            case PRESET -> tier == null ? null : new Preset(tier);
            case FIXED -> model == null ? null : new Fixed(model, effort);
        };
        boolean foreignTier = tier != null && kind != ChoiceKind.PRESET;
        boolean foreignModel = (model != null || effort != null) && kind != ChoiceKind.FIXED;
        if (choice == null || foreignTier || foreignModel) {
            throw new InvalidValueException(ModelRefusal.TASK_CHOICE_INVALID.with(AiTaskName.of(task)));
        }
        return choice;
    }

    /** Nothing is chosen yet for a task its stage does not work without. */
    record Unset() implements TaskChoice {}

    /** The user does not want the task. */
    record Off() implements TaskChoice {}

    /** The server picks the model of the tier, and another one when an update changes the tier. */
    record Preset(ModelTier tier) implements TaskChoice {

        public Preset {
            Objects.requireNonNull(tier, "tier");
        }
    }

    /** @param effort {@code null} when the server knows no levels of the model, so the request names none */
    record Fixed(ModelRef model, @Nullable Effort effort) implements TaskChoice {

        public Fixed {
            Objects.requireNonNull(model, "model");
        }
    }
}
