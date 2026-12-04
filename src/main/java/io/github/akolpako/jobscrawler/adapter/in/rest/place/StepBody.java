package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import org.jspecify.annotations.Nullable;

/**
 * A step of a path to a place: a known place by {@code id}, or a place by {@code kind} with the {@code code} of a
 * country or a region and the {@code name} of anything below a country.
 */
record StepBody(
        @Nullable String id,
        @KeysOf(PlaceKind.class) @Nullable String kind,
        @Nullable String code,
        @Nullable String name) {

    static StepBody from(PlaceStep step) {
        return new StepBody(step.id(), ApiKeys.ofNullable(step.kind()), step.code(), step.name());
    }
}
