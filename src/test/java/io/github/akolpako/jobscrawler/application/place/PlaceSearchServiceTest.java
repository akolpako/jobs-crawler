package io.github.akolpako.jobscrawler.application.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeTownRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.place.FoundPlace;
import io.github.akolpako.jobscrawler.application.port.in.place.KnownMatch;
import io.github.akolpako.jobscrawler.application.port.in.place.NewPlace;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceSearch;
import io.github.akolpako.jobscrawler.application.port.in.place.SearchPlacesUseCase;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PlaceSearchServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-24T08:00:00Z");

    private final FakePlaceRepository places = new FakePlaceRepository();
    private final FakeTownRepository towns = new FakeTownRepository();
    private final PlaceSearchService service = new PlaceSearchService(places, towns);

    private Place stored(PlaceFixture fixture) {
        return places.insert(fixture.unsaved().build());
    }

    private void switzerlandWithItsTowns() {
        Place country = stored(PlaceFixture.country());
        towns.downloads(places, new MutableClock(NOW)).download(country.id());
    }

    @Test
    void search_cityAndItsRegion_isOneLineWithThePathToTheCity() {
        PlaceSearch found = service.search("Luzer", Set.of());

        assertThat(found.found())
                .first()
                .isEqualTo(new FoundPlace(
                        PlaceKind.CITY,
                        true,
                        "Luzern",
                        "CH-LU",
                        null,
                        null,
                        "CH",
                        List.of(PlaceStep.country("CH"), PlaceStep.region("CH-LU", "Luzern"), PlaceStep.city("Luzern")),
                        List.of(new NewPlace(PlaceKind.COUNTRY, "Switzerland", "CH"))));
    }

    @Test
    void search_regionsAndCountriesOnly_givesTheRegionAlone() {
        PlaceSearch found = service.search("Luzer", Set.of(PlaceKind.COUNTRY, PlaceKind.REGION));

        assertThat(found.found())
                .first()
                .extracting(FoundPlace::kind, FoundPlace::withRegion, FoundPlace::path)
                .containsExactly(
                        PlaceKind.REGION, false, List.of(PlaceStep.country("CH"), PlaceStep.region("CH-LU", "Luzern")));
    }

    @Test
    void search_anotherName_saysWhichOneMatched() {
        PlaceSearch found = service.search("Genf", Set.of());

        assertThat(found.found())
                .first()
                .extracting(FoundPlace::name, FoundPlace::matched)
                .containsExactly("Geneva", "Genf");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Москва             | CITY   | Moscow
            Moscow             | CITY   | Moscow
            Санкт-Петербург    | CITY   | Saint Petersburg
            Казань             | CITY   | Kazan
            Kazan              | CITY   | Kazan
            Московская область | REGION | Moscow Province
            """)
    void search_placeOfRussia_isFound(String typed, PlaceKind kind, String name) {
        PlaceSearch found = service.search(typed, Set.of());

        assertThat(found.found())
                .first()
                .extracting(FoundPlace::kind, FoundPlace::name, FoundPlace::country)
                .containsExactly(kind, name, "RU");
    }

    @Test
    void search_countryName_comesBeforeRegionsAndCities() {
        PlaceSearch found = service.search("Luxem", Set.of());

        assertThat(found.found())
                .first()
                .extracting(FoundPlace::kind, FoundPlace::name, FoundPlace::path)
                .containsExactly(PlaceKind.COUNTRY, "Luxembourg", List.of(PlaceStep.country("LU")));
    }

    @Test
    void search_smallTownOfACountryWithoutItsTowns_isNotFound() {
        PlaceSearch found = service.search("Mägenwil", Set.of());

        assertThat(found.found()).isEmpty();
    }

    @Test
    void search_smallTownOfADownloadedCountry_isFoundWithTheRegionToAdd() {
        switzerlandWithItsTowns();

        PlaceSearch found = service.search("Maegenw", Set.of());

        assertThat(found.found())
                .singleElement()
                .extracting(FoundPlace::name, FoundPlace::region, FoundPlace::adds)
                .containsExactly("Mägenwil", "Aargau", List.of(new NewPlace(PlaceKind.REGION, "Aargau", "CH-AG")));
    }

    @Test
    void search_storedPlace_isKnownByAnotherNameAndNotFoundAgain() {
        Place country = stored(PlaceFixture.country());
        Place region = stored(PlaceFixture.region()
                .withParentId(country.id())
                .withName("Luzern")
                .withCode("CH-LU"));
        Place luzern = stored(PlaceFixture.city().withParentId(region.id()).withName("Luzern"));

        PlaceSearch found = service.search("Lucerne", Set.of());

        assertThat(found.known())
                .extracting(KnownMatch::place, KnownMatch::matched)
                .containsExactly(tuple(region, "Lucerne"), tuple(luzern, "Lucerne"));
        assertThat(found.found()).extracting(FoundPlace::name).doesNotContain("Luzern");
    }

    @Test
    void search_manyMatches_givesTheFirstEightAndHowManyMore() {
        PlaceSearch found = service.search("Ba", Set.of());

        assertThat(found.found()).hasSize(SearchPlacesUseCase.MOST);
        assertThat(found.more()).isPositive();
    }

    @Test
    void search_noLetter_isRefused() {
        assertThatThrownBy(() -> service.search("8005", Set.of())).isInstanceOf(InvalidValueException.class);
    }
}
