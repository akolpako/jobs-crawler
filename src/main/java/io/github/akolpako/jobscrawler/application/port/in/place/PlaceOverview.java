package io.github.akolpako.jobscrawler.application.port.in.place;

import java.util.List;

/**
 * The tree of places for the user.
 *
 * @param places the places by kind from the country down, then by name
 */
public record PlaceOverview(List<PlaceEntry> places) {}
