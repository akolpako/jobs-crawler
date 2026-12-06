package io.github.akolpako.jobscrawler.domain.model;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * How the server evaluates vacancies with a model. They belong to this machine, like the key: no archive or preset
 * brings them.
 *
 * @param briefs    whether a run writes briefs of companies with a web search
 * @param translate whether a run translates the texts of vacancies
 * @param cvAdvice  whether the text of the CV may go to the provider for recommendations
 * @param version   {@code null} until they are saved for the first time
 */
public record ModelSettings(
        ProviderKind provider,
        ModelChoice choice,
        boolean briefs,
        boolean translate,
        boolean cvAdvice,
        ModelLimits limits,
        @Nullable Long version) {

    /** What the server reads while nothing is saved. */
    public static final ModelSettings DEFAULT = new ModelSettings(
            ProviderKind.ANTHROPIC,
            new ModelChoice.Auto(ModelTier.BALANCED),
            true,
            true,
            true,
            ModelLimits.DEFAULT,
            null);

    public ModelSettings {
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(choice, "choice");
        Objects.requireNonNull(limits, "limits");
    }

    public ModelSettings withVersion(@Nullable Long changed) {
        return new ModelSettings(provider, choice, briefs, translate, cvAdvice, limits, changed);
    }
}
