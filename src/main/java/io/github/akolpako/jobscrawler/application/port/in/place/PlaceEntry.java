package io.github.akolpako.jobscrawler.application.port.in.place;

import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.place.PlaceHolds;
import io.github.akolpako.jobscrawler.domain.place.TownFile;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A place of the tree with what names it.
 *
 * @param spellings the spellings resolved to it, by key
 * @param heldBy    what keeps it from being deleted; for a city with the name of its region, what keeps the two
 * @param towns     where the file of the towns of a country stands; {@code null} for a country without a file and
 *                  for any other place
 */
public record PlaceEntry(Place place, List<PlaceAlias> spellings, PlaceHolds heldBy, TownFile.@Nullable State towns) {}
