package io.github.akolpako.jobscrawler.application.port.in.model;

import io.github.akolpako.jobscrawler.domain.model.CostProfile;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TierChoice;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What the form of the models needs, counted from the table and the models of the last accepted check.
 *
 * @param auto       whether the server can choose the models of the provider by a tier
 * @param checkedAt  when the provider last accepted the key; {@code null} before that
 * @param pricesAsOf {@code null} for a provider without a table
 * @param profile    {@code null} for a provider without a table
 * @param tiers      what each tier gives now; empty without a table
 */
public record ModelChoices(
        ProviderKind provider,
        boolean auto,
        @Nullable Instant checkedAt,
        @Nullable LocalDate pricesAsOf,
        @Nullable CostProfile profile,
        List<TierChoice> tiers,
        List<ChoosableModel> models) {

    public ModelChoices {
        Objects.requireNonNull(provider, "provider");
        tiers = List.copyOf(tiers);
        models = List.copyOf(models);
    }
}
