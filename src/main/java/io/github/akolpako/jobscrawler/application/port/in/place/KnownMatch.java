package io.github.akolpako.jobscrawler.application.port.in.place;

import io.github.akolpako.jobscrawler.domain.place.Place;
import org.jspecify.annotations.Nullable;

/**
 * A stored place a search found.
 *
 * @param matched the other name it was found by ({@code Lucerne} for {@code Luzern}); {@code null} when its own
 *                name matched
 */
public record KnownMatch(Place place, @Nullable String matched) {}
