package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.port.in.place.LocateVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.VacancyCity;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.place.PlaceKey;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Names the places of listed vacancies; the places and the spellings are read once a call. */
public final class CityPlacesService implements LocateVacanciesUseCase {

    private final PlaceRepository places;

    public CityPlacesService(PlaceRepository places) {
        this.places = places;
    }

    @Override
    public Map<String, CityPlaces> placesOf(Collection<VacancyCity> vacancies) {
        if (vacancies.isEmpty()) {
            return Map.of();
        }
        boolean located =
                vacancies.stream().anyMatch(vacancy -> !vacancy.placeIds().isEmpty());
        PlaceTree tree = new PlaceTree(located ? places.findAll() : List.of(), List.of());
        Set<String> remote = remoteKeys(vacancies);
        Map<String, CityPlaces> result = new LinkedHashMap<>();
        for (VacancyCity vacancy : vacancies) {
            result.put(vacancy.vacancyId(), CityPlaces.of(vacancy.city(), vacancy.placeIds(), tree, remote));
        }
        return result;
    }

    private Set<String> remoteKeys(Collection<VacancyCity> vacancies) {
        Set<String> keys = vacancies.stream()
                .filter(vacancy -> vacancy.placeIds().isEmpty())
                .flatMap(vacancy -> PlaceKey.of(vacancy.city()).stream())
                .collect(Collectors.toSet());
        if (keys.isEmpty()) {
            return Set.of();
        }
        return places.findAliasesByKeys(keys).stream()
                .filter(alias -> alias.state() instanceof AliasState.Remote)
                .map(PlaceAlias::key)
                .collect(Collectors.toSet());
    }
}
