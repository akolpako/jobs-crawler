package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.List;
import java.util.Map;

/**
 * Three fetched vacancies and what their cities were recognised as: {@value #IN_KOENIZ} in Köniz (canton Bern,
 * Switzerland), {@value #REMOTE} remote and {@value #UNRECOGNISED} with a city that names no known place.
 */
public final class LocatedVacanciesFixture {

    public static final String IN_KOENIZ = "v-koeniz";
    public static final String REMOTE = "v-remote";
    public static final String UNRECOGNISED = "v-unrecognised";

    private LocatedVacanciesFixture() {}

    public static List<Vacancy> vacancies() {
        return List.of(vacancy(IN_KOENIZ, "Köniz"), vacancy(REMOTE, "Remote"), vacancy(UNRECOGNISED, "Atlantis"));
    }

    /** By vacancy id, without the unrecognised one, as a batch carries it. */
    public static Map<String, CityPlaces> located() {
        CityPlaces.PlacePath koeniz = new CityPlaces.PlacePath(
                PlaceFixture.city().withName("Köniz").build(),
                List.of(
                        PlaceFixture.country().build(),
                        PlaceFixture.region().withName("Bern").withCode("CH-BE").build()));
        return Map.of(IN_KOENIZ, new CityPlaces.Located(List.of(koeniz)), REMOTE, new CityPlaces.Remote("remote"));
    }

    private static Vacancy vacancy(String id, String city) {
        return VacancyFixture.create().withId(id).withCity(city).fetched().build();
    }
}
