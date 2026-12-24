package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.List;
import java.util.Map;

/**
 * Four fetched vacancies and what their cities were recognised as: {@value #IN_KOENIZ} in Köniz (canton Bern,
 * Switzerland), {@value #REMOTE} remote, {@value #UNRECOGNISED} with a city that names no known place and
 * {@value #NO_PLACE} with the city "Opportunity", which the user decided gets no place.
 */
public final class LocatedVacanciesFixture {

    public static final String IN_KOENIZ = "v-koeniz";
    public static final String REMOTE = "v-remote";
    public static final String UNRECOGNISED = "v-unrecognised";
    public static final String NO_PLACE = "v-no-place";

    private LocatedVacanciesFixture() {}

    public static List<Vacancy> vacancies() {
        return List.of(
                vacancy(IN_KOENIZ, "Köniz"),
                vacancy(REMOTE, "Remote"),
                vacancy(UNRECOGNISED, "Atlantis"),
                vacancy(NO_PLACE, "Opportunity"));
    }

    /** By vacancy id, without the unrecognised one, as a batch carries it. */
    public static Map<String, CityPlaces> located() {
        CityPlaces.PlacePath koeniz = new CityPlaces.PlacePath(
                PlaceFixture.city().withName("Köniz").build(),
                List.of(
                        PlaceFixture.country().build(),
                        PlaceFixture.region().withName("Bern").withCode("CH-BE").build()));
        return Map.of(
                IN_KOENIZ,
                new CityPlaces.Located(List.of(koeniz)),
                REMOTE,
                new CityPlaces.Remote("remote"),
                NO_PLACE,
                new CityPlaces.NoPlace("opportunity"));
    }

    private static Vacancy vacancy(String id, String city) {
        return VacancyFixture.create().withId(id).withCity(city).fetched().build();
    }
}
