package io.github.akolpako.jobscrawler.domain.place;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PlaceTreeTest {

    private static final String GERMANY = "place-de";
    private static final String VAUD = "place-ch-vd";
    private static final Place SWITZERLAND = PlaceFixture.country().build();
    private static final Place ZUG_REGION = PlaceFixture.region().build();
    private static final Place ZUG = PlaceFixture.city().build();
    private static final Place CHAM =
            PlaceFixture.city().withId("place-cham").withName("Cham").build();
    private static final Place GENEVE = PlaceFixture.city()
            .withId("place-geneve")
            .withName("Genève")
            .withParentId(PlaceFixture.SWITZERLAND)
            .build();
    private static final Place VAUD_REGION = PlaceFixture.region()
            .withId(VAUD)
            .withName("Vaud")
            .withCode("CH-VD")
            .build();
    private static final Place DEUTSCHLAND = PlaceFixture.country()
            .withId(GERMANY)
            .withName("Germany")
            .withCode("DE")
            .build();

    private static PlaceTree tree() {
        return new PlaceTree(
                List.of(SWITZERLAND, ZUG_REGION, ZUG, CHAM, GENEVE, VAUD_REGION, DEUTSCHLAND),
                List.of(
                        PlaceAliasFixture.create()
                                .withRaw("Genf")
                                .resolved(GENEVE.id())
                                .build(),
                        PlaceAliasFixture.create()
                                .withRaw("Zug, Cham")
                                .resolved(ZUG.id(), CHAM.id())
                                .build()));
    }

    private static Place cityIn(String parentId, String name) {
        return PlaceFixture.city()
                .unsaved()
                .withParentId(parentId)
                .withName(name)
                .build();
    }

    @Nested
    class Find {

        @Test
        void regionByCode_ignoresItsName() {
            assertThat(tree().find(PlaceKind.REGION, "ch-zg", "Kanton Zug", SWITZERLAND))
                    .contains(ZUG_REGION);
        }

        @Test
        void cityByNameUnderParent_ignoresCaseAndAccents() {
            assertThat(tree().find(PlaceKind.CITY, null, "CHAM", ZUG_REGION)).contains(CHAM);
        }

        @Test
        void cityUnderAnotherParent_isNotFound() {
            assertThat(tree().find(PlaceKind.CITY, null, "Cham", SWITZERLAND)).isEmpty();
        }

        @Test
        void cityBySpellingOfOnePlace_findsThatPlace() {
            assertThat(tree().find(PlaceKind.CITY, null, "Genf", SWITZERLAND)).contains(GENEVE);
        }

        @Test
        void cityBySpellingOfSeveralPlaces_isNotFound() {
            assertThat(tree().find(PlaceKind.CITY, null, "Zug, Cham", ZUG_REGION))
                    .isEmpty();
        }
    }

    @Nested
    class Settled {

        @Test
        void regionWithCityOfItsName_isTheCity() {
            assertThat(tree().settled(ZUG_REGION)).isEqualTo(ZUG);
        }

        @Test
        void regionWithoutCityOfItsName_staysTheRegion() {
            assertThat(tree().settled(VAUD_REGION)).isEqualTo(VAUD_REGION);
        }

        @Test
        void city_isItself() {
            assertThat(tree().settled(CHAM)).isEqualTo(CHAM);
        }
    }

    @Nested
    class SimilarTo {

        @Test
        void sameCityUnderCountryAndUnderRegion_isSimilar() {
            assertThat(tree().similarTo(cityIn(PlaceFixture.SWITZERLAND, "Cham")))
                    .contains(CHAM);
        }

        @ParameterizedTest
        @ValueSource(strings = {"Chamm", "Chan", "Cha m", "Genvee", "Gene", "Geneve-Cointrin"})
        void nameAtMostTheAllowedLettersApartOrStartingWithIt_isSimilar(String name) {
            assertThat(tree().similarTo(cityIn(VAUD, name))).isPresent();
        }

        @Test
        void oneLetterApartFromShortName_isSimilar() {
            assertThat(tree().similarTo(cityIn(VAUD, "Zog"))).contains(ZUG);
        }

        @Test
        void twoLettersApartFromLongName_isSimilar() {
            assertThat(tree().similarTo(cityIn(VAUD, "Genfee"))).contains(GENEVE);
        }

        @ParameterizedTest
        @ValueSource(strings = {"Baar", "Risch", "Steinhausen", "Hünenberg", "Gen"})
        void neighbourWithAnotherName_isNotSimilar(String name) {
            assertThat(tree().similarTo(cityIn(PlaceFixture.ZUG_REGION, name))).isEmpty();
        }

        @Test
        void sameNameInAnotherCountry_isNotSimilar() {
            assertThat(tree().similarTo(cityIn(GERMANY, "Cham"))).isEmpty();
        }

        @Test
        void sameNameOfAnotherKind_isNotSimilar() {
            assertThat(tree().similarTo(PlaceFixture.district()
                            .unsaved()
                            .withParentId(CHAM.id())
                            .withName("Zug")
                            .build()))
                    .isEmpty();
        }

        @Test
        void sameKeyAndAnotherSimilar_prefersTheSameKey() {
            assertThat(tree().similarTo(cityIn(VAUD, "Zug"))).contains(ZUG);
        }
    }
}
