package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.RoleChoice;
import io.github.akolpako.jobscrawler.domain.model.TierChoice;
import org.jspecify.annotations.Nullable;

/**
 * The models a tier gives now.
 *
 * @param small         the id of the model of the filter, the places and the translation; {@code null} when none of
 *     the tier's models is available
 * @param large         the id of the model of the rating and the briefs; {@code null} as {@code small}
 * @param smallFallback whether {@code small} is not the first model of the tier's list
 * @param largeFallback whether {@code large} is not the first model of the tier's list
 * @param smallPreferred the first model of the tier's list for {@code small}, which a fallback stands in for;
 *     {@code null} when {@code small} is
 * @param largePreferred the same for {@code large}
 */
record TierChoiceBody(
        @KeysOf(ModelTier.class) String tier,
        @Nullable String small,
        @Nullable String large,
        boolean smallFallback,
        boolean largeFallback,
        @Nullable String smallPreferred,
        @Nullable String largePreferred) {

    static TierChoiceBody from(TierChoice choice) {
        RoleChoice small = choice.small();
        RoleChoice large = choice.large();
        return new TierChoiceBody(
                ApiKeys.of(choice.tier()),
                small == null ? null : small.model(),
                large == null ? null : large.model(),
                small != null && small.fallback(),
                large != null && large.fallback(),
                small == null ? null : small.preferred(),
                large == null ? null : large.preferred());
    }
}
