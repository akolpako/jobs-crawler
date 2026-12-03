package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import org.jspecify.annotations.Nullable;

/**
 * A step of a path to a place: a known place by {@code id}, or a place by {@code kind} ({@code country},
 * {@code region}, {@code city}, {@code district}) with the {@code code} of a country or a region and the
 * {@code name} of anything below a country.
 */
record StepBody(
        @Nullable String id,
        @Nullable String kind,
        @Nullable String code,
        @Nullable String name) {

    static StepBody from(PlaceStep step) {
        return new StepBody(step.id(), ApiKeys.ofNullable(step.kind()), step.code(), step.name());
    }

    PlaceStep toStep() {
        String kindKey = kind;
        return new PlaceStep(id, kindKey == null ? null : ApiKeys.parse(PlaceKind.class, kindKey, "kind"), code, name);
    }
}
