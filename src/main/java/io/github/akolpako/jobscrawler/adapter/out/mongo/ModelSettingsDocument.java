package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ModelMode;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import org.bson.types.Decimal128;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * The AI settings of this machine, flat: the choice of models is {@code mode} with either {@code tier} or both models.
 * Neither the export nor an import touches this collection.
 *
 * @param tier       only with {@code auto}
 * @param smallModel only with {@code manual}
 * @param largeModel only with {@code manual}
 * @param cvAdvice   absent in documents stored before it existed, read as {@code true}
 */
@Document(ModelSettingsDocument.COLLECTION)
public record ModelSettingsDocument(
        @Id String id,
        String provider,
        String mode,
        @Nullable String tier,
        @Nullable String smallModel,
        @Nullable String largeModel,
        boolean briefs,
        boolean translate,
        @Nullable Boolean cvAdvice,
        LimitsDocument limits,
        @Version @Nullable Long version) {

    public static final String COLLECTION = "model_settings";

    /** The collection holds this one document. */
    public static final String ID = "model";

    public static ModelSettingsDocument from(ModelSettings settings) {
        ModelChoice choice = settings.choice();
        return new ModelSettingsDocument(
                ID,
                Keys.of(settings.provider()),
                Keys.of(choice.mode()),
                choice instanceof ModelChoice.Auto auto ? Keys.of(auto.tier()) : null,
                choice instanceof ModelChoice.Manual manual ? manual.smallModel() : null,
                choice instanceof ModelChoice.Manual manual ? manual.largeModel() : null,
                settings.briefs(),
                settings.translate(),
                settings.cvAdvice(),
                LimitsDocument.from(settings.limits()),
                settings.version());
    }

    // A document the domain refuses is a fault of the store, not of a client.
    public ModelSettings toDomain() {
        try {
            return new ModelSettings(
                    Keys.parse(ProviderKind.class, provider),
                    ModelChoice.of(
                            Keys.parse(ModelMode.class, mode),
                            Keys.parseNullable(ModelTier.class, tier),
                            smallModel,
                            largeModel),
                    briefs,
                    translate,
                    !Boolean.FALSE.equals(cvAdvice),
                    limits.toDomain(),
                    version);
        } catch (InvalidValueException e) {
            throw new IllegalStateException(e.getMessage(), e);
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
