package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import java.util.Objects;

/** The stores the places are read and changed in: the places, the vacancies in them and the sources' locations. */
public record PlaceStores(PlaceRepository places, VacancyRepository vacancies, SourceConfigRepository sources) {

    public PlaceStores {
        Objects.requireNonNull(places, "places");
        Objects.requireNonNull(vacancies, "vacancies");
        Objects.requireNonNull(sources, "sources");
    }
}
