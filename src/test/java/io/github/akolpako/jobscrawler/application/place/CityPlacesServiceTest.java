package io.github.akolpako.jobscrawler.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.port.in.place.VacancyCity;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.place.Place;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CityPlacesServiceTest {

    private final FakePlaceRepository places = new FakePlaceRepository();
    private final CityPlacesService service = new CityPlacesService(places);

    private Place storedCountry() {
        return places.insert(PlaceFixture.country().unsaved().build());
    }

    @Test
    void placesOf_locatedVacancy_givesItsPlaceWithThePath() {
        Place country = storedCountry();
        Place bern = places.insert(PlaceFixture.city()
                .unsaved()
                .withName("Bern")
                .withParentId(country.id())
                .build());

        Map<String, CityPlaces> located =
                service.placesOf(List.of(new VacancyCity("vacancy-1", "3011 Bern", List.of(bern.id()))));

        assertThat(located)
                .containsExactly(Map.entry(
                        "vacancy-1",
                        new CityPlaces.Located(List.of(new CityPlaces.PlacePath(bern, List.of(country))))));
    }

    @Test
    void placesOf_citySpellingMeaningRemoteWork_givesTheKeyOfTheSpelling() {
        places.insertAlias(
                PlaceAliasFixture.create().withRaw("Remote").remote().unsaved().build());

        Map<String, CityPlaces> located = service.placesOf(List.of(new VacancyCity("vacancy-1", "Remote", List.of())));

        assertThat(located).containsExactly(Map.entry("vacancy-1", new CityPlaces.Remote("remote")));
    }

    @Test
    void placesOf_citySpellingThatGetsNoPlace_givesTheKeyOfTheSpelling() {
        places.insertAlias(PlaceAliasFixture.create()
                .withRaw("Opportunity")
                .noPlace()
                .unsaved()
                .build());

        Map<String, CityPlaces> located =
                service.placesOf(List.of(new VacancyCity("vacancy-1", "Opportunity", List.of())));

        assertThat(located).containsExactly(Map.entry("vacancy-1", new CityPlaces.NoPlace("opportunity")));
    }

    @Test
    void placesOf_spellingTheAgentIsUnsureAbout_isUnrecognised() {
        places.insertAlias(
                PlaceAliasFixture.create().withRaw("Baar").unsure().unsaved().build());

        Map<String, CityPlaces> located = service.placesOf(List.of(new VacancyCity("vacancy-1", "Baar", List.of())));

        assertThat(located).containsExactly(Map.entry("vacancy-1", CityPlaces.UNRECOGNISED));
    }

    @Test
    void placesOf_noVacancies_isEmpty() {
        Map<String, CityPlaces> located = service.placesOf(List.of());

        assertThat(located).isEmpty();
    }
}
