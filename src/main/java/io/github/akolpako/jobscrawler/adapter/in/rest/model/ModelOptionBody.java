package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelOption;
import io.github.akolpako.jobscrawler.application.port.in.model.Pricing;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * One model to choose.
 *
 * @param efforts       the levels it can work at; empty when it has none or none are known
 * @param defaultEffort the level stored when a save names none; {@code null} when it has none or it is not known
 * @param webSearch     {@code null} when the provider does not say
 * @param pricing       what the server knows of its price
 * @param costs         only the tasks the server has figures for; empty without a price
 */
record ModelOptionBody(
        String id,
        String name,
        @KeysOf(Effort.class) List<String> efforts,
        @KeysOf(Effort.class) @Nullable String defaultEffort,
        @Nullable Boolean webSearch,
        @KeysOf(Pricing.class) String pricing,
        List<TaskCostBody> costs) {

    static ModelOptionBody from(ModelOption option) {
        return new ModelOptionBody(
                option.id(),
                option.name(),
                option.efforts().stream().map(ApiKeys::of).toList(),
                ApiKeys.ofNullable(option.defaultEffort()),
                option.webSearch(),
                ApiKeys.of(option.pricing()),
                option.costs().entrySet().stream()
                        .sorted(Map.Entry.comparingByKey())
                        .map(cost -> new TaskCostBody(ApiKeys.of(cost.getKey()), cost.getValue()))
                        .toList());
    }
}
