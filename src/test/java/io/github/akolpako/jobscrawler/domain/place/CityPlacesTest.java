package io.github.akolpako.jobscrawler.domain.place;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CityPlacesTest {

    private static final Place SWITZERLAND = PlaceFixture.country().build();
    private static final Place ZUG_REGION = PlaceFixture.region().build();
    private static final Place ZUG = PlaceFixture.city().build();
    private static final Place CHAM =
            PlaceFixture.city().withId("place-cham").withName("Cham").build();
    private static final PlaceTree TREE = new PlaceTree(List.of(SWITZERLAND, ZUG_REGION, ZUG, CHAM), List.of());

    @Test
    void of_placeIds_givesEachPlaceWithThePlacesAboveItFromTheCountry() {
        CityPlaces places = CityPlaces.of("Zug or Cham", List.of(PlaceFixture.ZUG, "place-cham"), TREE, Map.of());

        assertThat(places)
                .isEqualTo(new CityPlaces.Located(List.of(
                        new CityPlaces.PlacePath(ZUG, List.of(SWITZERLAND, ZUG_REGION)),
                        new CityPlaces.PlacePath(CHAM, List.of(SWITZERLAND, ZUG_REGION)))));
    }

    @Test
    void of_country_hasNothingAbove() {
        CityPlaces places = CityPlaces.of("Schweiz", List.of(PlaceFixture.SWITZERLAND), TREE, Map.of());

        assertThat(places).isEqualTo(new CityPlaces.Located(List.of(new CityPlaces.PlacePath(SWITZERLAND, List.of()))));
    }

    @Test
    void of_spellingMeaningRemoteWork_givesItsKey() {
        CityPlaces places = CityPlaces.of("Remote, CH", List.of(), TREE, Map.of("remote ch", new AliasState.Remote()));

        assertThat(places).isEqualTo(new CityPlaces.Remote("remote ch"));
    }

    @Test
    void of_spellingThatGetsNoPlace_givesItsKey() {
        CityPlaces places =
                CityPlaces.of("Nice to have", List.of(), TREE, Map.of("nice to have", new AliasState.NoPlace()));

        assertThat(places).isEqualTo(new CityPlaces.NoPlace("nice to have"));
    }

    @Test
    void judgedCity_spellingThatGetsNoPlace_isLeftOut() {
        assertThat(new CityPlaces.NoPlace("nice to have").judgedCity("Nice to have"))
                .isNull();
    }

    @Test
    void judgedCity_anyOtherSpelling_isTheCity() {
        assertThat(CityPlaces.UNRECOGNISED.judgedCity("Baar")).isEqualTo("Baar");
        assertThat(new CityPlaces.Remote("remote").judgedCity("Remote")).isEqualTo("Remote");
    }

    @Test
    void of_spellingNotMarked_isUnrecognised() {
        CityPlaces places = CityPlaces.of("Baar", List.of(), TREE, Map.of("remote ch", new AliasState.Remote()));

        assertThat(places).isEqualTo(CityPlaces.UNRECOGNISED);
    }

    @Test
    void of_noCity_isUnrecognised() {
        CityPlaces places = CityPlaces.of(null, List.of(), TREE, Map.of("remote ch", new AliasState.Remote()));

        assertThat(places).isEqualTo(CityPlaces.UNRECOGNISED);
    }

    @Test
    void of_placeGoneFromTheTree_isLeftOut() {
        CityPlaces places = CityPlaces.of("Zug", List.of("place-gone"), TREE, Map.of());

        assertThat(places).isEqualTo(CityPlaces.UNRECOGNISED);
    }
}
