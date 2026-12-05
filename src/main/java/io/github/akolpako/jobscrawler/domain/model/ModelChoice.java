package io.github.akolpako.jobscrawler.domain.model;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** Which models evaluate: the server picks them by a tier, or the user names a small and a large one. */
public sealed interface ModelChoice {

    int MAX_MODEL = 100;

    ModelMode mode();

    /**
     * The choice of flat fields, as documents and requests carry it: a tier only with {@code auto}, both models only
     * with {@code manual}.
     *
     * @throws InvalidValueException when the fields do not make one of the two choices
     */
    static ModelChoice of(
            ModelMode mode, @Nullable ModelTier tier, @Nullable String smallModel, @Nullable String largeModel) {
        return switch (mode) {
            case AUTO -> auto(tier, smallModel, largeModel);
            case MANUAL -> manual(tier, smallModel, largeModel);
        };
    }

    private static ModelChoice auto(
            @Nullable ModelTier tier, @Nullable String smallModel, @Nullable String largeModel) {
        if (tier == null || smallModel != null || largeModel != null) {
            throw new InvalidValueException(ModelRefusal.CHOICE_INVALID.with());
        }
        return new Auto(tier);
    }

    private static ModelChoice manual(
            @Nullable ModelTier tier, @Nullable String smallModel, @Nullable String largeModel) {
        if (tier != null || smallModel == null || largeModel == null) {
            throw new InvalidValueException(ModelRefusal.CHOICE_INVALID.with());
        }
        return new Manual(smallModel, largeModel);
    }

    /** The server picks the models of the tier from those the key may use. */
    record Auto(ModelTier tier) implements ModelChoice {

        public Auto {
            Objects.requireNonNull(tier, "tier");
        }

        @Override
        public ModelMode mode() {
            return ModelMode.AUTO;
        }
    }

    /**
     * @param smallModel the id of the model of the filter, the places and the translation
     * @param largeModel the id of the model of the rating and the briefs
     */
    record Manual(String smallModel, String largeModel) implements ModelChoice {

        public Manual {
            requireName(smallModel, "smallModel");
            requireName(largeModel, "largeModel");
        }

        @Override
        public ModelMode mode() {
            return ModelMode.MANUAL;
        }

        private static void requireName(String model, String field) {
            Objects.requireNonNull(model, field);
            if (model.isBlank() || model.length() > MAX_MODEL) {
                throw new InvalidValueException(ModelRefusal.MODEL_NAME.with(field, MAX_MODEL));
            }
        }
    }
}
