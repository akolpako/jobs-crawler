package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import java.util.List;
import java.util.Set;

/**
 * The stored places and the user's countries among them: those the switched on sources search in. The server
 * downloads the towns of no other country by itself, as one vacancy abroad is enough to store a country.
 */
public record UserCountries(PlaceRepository places, SourceConfigRepository sources, SourceCountries ofSites) {

    Set<String> codes() {
        return new KnownPlaces(places, sources).searchCountries(ofSites, new PlaceTree(places.findAll(), List.of()));
    }
}
