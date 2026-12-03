package io.github.akolpako.jobscrawler.application.port.in.place;

import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import java.util.Collection;
import java.util.Map;

/** What the cities of the vacancies of one answer stand for, read once for all of them. */
public interface LocateVacanciesUseCase {

    /** By vacancy id; a vacancy left out stands for nothing known. */
    Map<String, CityPlaces> placesOf(Collection<VacancyCity> vacancies);
}
