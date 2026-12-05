package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelChoices;
import io.github.akolpako.jobscrawler.domain.model.CostProfile;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What the form of the models needs.
 *
 * @param auto       whether the server can choose the models by a tier
 * @param checkedAt  when the provider last accepted the key; {@code null} before that, and then every model of the
 *     table counts as available and {@code models[].available} is {@code null}
 * @param pricesAsOf the date the prices were compared with the provider's page; {@code null} without a table
 * @param profile    the run the cost of a model is estimated on; {@code null} without a table
 */
record ModelChoicesBody(
        @KeysOf(ProviderKind.class) String provider,
        boolean auto,
        @Nullable Instant checkedAt,
        @Nullable LocalDate pricesAsOf,
        @Nullable CostProfileBody profile,
        List<TierChoiceBody> tiers,
        List<ChoosableModelBody> models) {

    static ModelChoicesBody from(ModelChoices choices) {
        CostProfile profile = choices.profile();
        return new ModelChoicesBody(
                ApiKeys.of(choices.provider()),
                choices.auto(),
                choices.checkedAt(),
                choices.pricesAsOf(),
                profile == null ? null : CostProfileBody.from(profile),
                choices.tiers().stream().map(TierChoiceBody::from).toList(),
                choices.models().stream().map(ChoosableModelBody::from).toList());
    }
}
