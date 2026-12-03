package io.github.akolpako.jobscrawler.application.port.in.place;

import org.jspecify.annotations.Nullable;

/**
 * A change of a place by the user; what is {@code null} stays. A code is not changed: it comes with the country or
 * the region.
 *
 * @param name     the new name; a country has none but the one of its code
 * @param parentId the place to move it into
 * @param distinct whether the user says it differs from the place it looks like
 */
public record PlaceEdit(@Nullable String name, @Nullable String parentId, boolean distinct) {}
