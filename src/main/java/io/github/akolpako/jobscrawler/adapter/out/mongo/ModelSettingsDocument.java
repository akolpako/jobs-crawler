package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ChoiceKind;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.StageWorker;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bson.types.Decimal128;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * The AI settings of this machine: the choice of each task by its key. Neither the export nor an import touches this
 * collection.
 *
 * @param tasks a task absent here is one an older server did not know: off, or without a model when its stage needs it
 */
@Document(ModelSettingsDocument.COLLECTION)
public record ModelSettingsDocument(
        @Id String id,
        Map<String, TaskChoiceDocument> tasks,
        String evaluate,
        String prepare,
        LimitsDocument limits,
        @Version @Nullable Long version) {

    public static final String COLLECTION = "model_settings";

    /** The collection holds this one document. */
    public static final String ID = "model";

    public static ModelSettingsDocument from(AiSettings settings) {
        Map<String, TaskChoiceDocument> tasks = new LinkedHashMap<>();
        settings.tasks().forEach((task, choice) -> tasks.put(Keys.of(task), TaskChoiceDocument.from(choice)));
        return new ModelSettingsDocument(
                ID,
                tasks,
                Keys.of(settings.evaluate()),
                Keys.of(settings.prepare()),
                LimitsDocument.from(settings.limits()),
                settings.version());
    }

    // A document the domain refuses is a fault of the store, not of a client.
    public AiSettings toDomain() {
        try {
            Map<AiTask, TaskChoice> choices = new EnumMap<>(AiTask.class);
            tasks.forEach((key, choice) -> {
                AiTask task = Keys.parse(AiTask.class, key);
                choices.put(task, choice.toDomain(task));
            });
            return new AiSettings(
                    choices,
                    Keys.parse(StageWorker.class, evaluate),
                    Keys.parse(StageWorker.class, prepare),
                    limits.toDomain(),
                    version);
        } catch (InvalidValueException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    /**
     * What the user chose for one task, flat.
     *
     * @param tier     only with {@code preset}
     * @param provider only with {@code fixed}, as {@code model}
     * @param effort   only with {@code fixed}, and there absent for a model without known levels
     */
    public record TaskChoiceDocument(
            String choice,
            @Nullable String tier,
            @Nullable String provider,
            @Nullable String model,
            @Nullable String effort) {

        static TaskChoiceDocument from(TaskChoice choice) {
            String kind = Keys.of(choice.kind());
            return switch (choice) {
                case TaskChoice.Unset _, TaskChoice.Off _ -> new TaskChoiceDocument(kind, null, null, null, null);
                case TaskChoice.Preset preset -> new TaskChoiceDocument(kind, Keys.of(preset.tier()), null, null, null);
                case TaskChoice.Fixed fixed ->
                    new TaskChoiceDocument(
                            kind,
                            null,
                            Keys.of(fixed.model().provider()),
                            fixed.model().model(),
                            Keys.ofNullable(fixed.effort()));
            };
        }

        TaskChoice toDomain(AiTask task) {
            ProviderKind asked = Keys.parseNullable(ProviderKind.class, provider);
            String chosen = model;
            return TaskChoice.of(
                    task,
                    Keys.parse(ChoiceKind.class, choice),
                    Keys.parseNullable(ModelTier.class, tier),
                    asked == null || chosen == null ? null : new ModelRef(asked, chosen),
                    Keys.parseNullable(Effort.class, effort));
        }
    }

    record LimitsDocument(int vacanciesPerStage, Decimal128 costUsd) {

        static LimitsDocument from(ModelLimits limits) {
            return new LimitsDocument(limits.vacanciesPerStage(), new Decimal128(limits.costUsd()));
        }

        ModelLimits toDomain() {
            return new ModelLimits(vacanciesPerStage, costUsd.bigDecimalValue());
        }
    }
}
