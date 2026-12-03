package io.github.akolpako.jobscrawler.application.port.in.place;

import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import org.jspecify.annotations.Nullable;

/**
 * A place a choice would store above the one chosen.
 *
 * @param code the code of a country or a region; {@code null} for a city
 */
public record NewPlace(
        PlaceKind kind, String name, @Nullable String code) {}
