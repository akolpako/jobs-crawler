package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ModelMode;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import org.jspecify.annotations.Nullable;

/**
 * The AI settings as stored, or the defaults while nothing is.
 *
 * @param tier       only with {@code auto}
 * @param smallModel only with {@code manual}: the model of the filter, the places and the translation
 * @param largeModel only with {@code manual}: the model of the rating and the briefs
 * @param cvAdvice   whether the text of the CV may go to the provider for recommendations
 * @param version    {@code null} while nothing is stored; a save sends it back
 */
record ModelSettingsBody(
        @KeysOf(ProviderKind.class) String provider,
        @KeysOf(ModelMode.class) String mode,
        @KeysOf(ModelTier.class) @Nullable String tier,
        @Nullable String smallModel,
        @Nullable String largeModel,
        boolean briefs,
        boolean translate,
        boolean cvAdvice,
        ModelLimitsBody limits,
        @Nullable Long version) {

    static ModelSettingsBody from(ModelSettings settings) {
        ModelChoice choice = settings.choice();
        return new ModelSettingsBody(
                ApiKeys.of(settings.provider()),
                ApiKeys.of(choice.mode()),
                choice instanceof ModelChoice.Auto auto ? ApiKeys.of(auto.tier()) : null,
                choice instanceof ModelChoice.Manual manual ? manual.smallModel() : null,
                choice instanceof ModelChoice.Manual manual ? manual.largeModel() : null,
                settings.briefs(),
                settings.translate(),
                settings.cvAdvice(),
                ModelLimitsBody.from(settings.limits()),
                settings.version());
    }
}
