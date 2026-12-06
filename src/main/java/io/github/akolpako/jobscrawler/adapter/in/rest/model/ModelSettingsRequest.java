package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ModelMode;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import org.jspecify.annotations.Nullable;

/**
 * The AI settings to save, as a whole. Fields are {@code @Nullable} because a request body may omit them; {@link
 * #toDomain} rejects a missing one, except those that belong to the other mode.
 *
 * @param tier       required with {@code auto}, absent with {@code manual}
 * @param smallModel required with {@code manual}, absent with {@code auto}
 * @param largeModel required with {@code manual}, absent with {@code auto}
 * @param cvAdvice   whether the text of the CV may go to the provider; absent reads as {@code true}, the default
 * @param version    the version read; {@code null} when nothing was stored. A save with another one is refused with 409
 */
record ModelSettingsRequest(
        @KeysOf(ProviderKind.class) @Nullable String provider,
        @KeysOf(ModelMode.class) @Nullable String mode,
        @KeysOf(ModelTier.class) @Nullable String tier,
        @Nullable String smallModel,
        @Nullable String largeModel,
        @Nullable Boolean briefs,
        @Nullable Boolean translate,
        @Nullable Boolean cvAdvice,
        @Nullable ModelLimitsRequest limits,
        @Nullable Long version) {

    ModelSettings toDomain() {
        ProviderKind kind = ApiKeys.parse(ProviderKind.class, Requests.required(provider, "provider"), "provider");
        ModelMode chosen = ApiKeys.parse(ModelMode.class, Requests.required(mode, "mode"), "mode");
        String tierKey = tier;
        ModelTier level = tierKey == null ? null : ApiKeys.parse(ModelTier.class, tierKey, "tier");
        boolean withBriefs = Requests.required(briefs, "briefs");
        boolean withTranslation = Requests.required(translate, "translate");
        ModelLimitsRequest bounds = Requests.required(limits, "limits");
        return new ModelSettings(
                kind,
                ModelChoice.of(chosen, level, smallModel, largeModel),
                withBriefs,
                withTranslation,
                !Boolean.FALSE.equals(cvAdvice),
                bounds.toDomain(),
                version);
    }
}
