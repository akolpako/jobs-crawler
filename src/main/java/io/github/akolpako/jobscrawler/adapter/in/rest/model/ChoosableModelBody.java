package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.model.ChoosableModel;
import io.github.akolpako.jobscrawler.domain.model.ModelLifecycle;
import io.github.akolpako.jobscrawler.domain.model.StepCosts;
import org.jspecify.annotations.Nullable;

/**
 * A model of the table or of the last accepted check.
 *
 * @param line      {@code null} when neither the table nor the provider gives one
 * @param lifecycle {@code null} when the provider has not offered the model
 * @param available whether the provider offered it at the last accepted check; {@code null} before one
 * @param priced    whether the server knows its price
 * @param known     whether the table of the server has it; automatic choice takes only such a model
 * @param webSearch {@code null} when the provider did not say
 * @param cost      dollars of each step of the profile on this model; {@code null} without a price
 */
record ChoosableModelBody(
        String id,
        String name,
        @Nullable String line,
        @KeysOf(ModelLifecycle.class) @Nullable String lifecycle,
        @Nullable Boolean available,
        boolean priced,
        boolean known,
        @Nullable Boolean webSearch,
        @Nullable StepCostsBody cost) {

    static ChoosableModelBody from(ChoosableModel model) {
        StepCosts cost = model.cost();
        return new ChoosableModelBody(
                model.id(),
                model.name(),
                model.line(),
                ApiKeys.ofNullable(model.lifecycle()),
                model.available(),
                model.priced(),
                model.known(),
                model.webSearch(),
                cost == null ? null : StepCostsBody.from(cost));
    }
}
