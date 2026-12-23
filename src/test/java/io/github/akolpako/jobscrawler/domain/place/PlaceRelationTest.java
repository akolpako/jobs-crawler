package io.github.akolpako.jobscrawler.domain.place;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class PlaceRelationTest {

    private static final String ZURICH_REGION = "place-ch-zh";
    private static final String WINTERTHUR = "place-winterthur";
    private static final String OERLIKON = "place-oerlikon";
    private static final String CHAM = "place-cham";
    private static final String BERN = "place-bern";
    private static final String VAUD = "place-ch-vd";
    private static final String LAUSANNE = "place-lausanne";

    private static final PlaceTree TREE = new PlaceTree(
            List.of(
                    PlaceFixture.country().build(),
                    PlaceFixture.region().build(),
                    PlaceFixture.city().build(),
                    PlaceFixture.city().withId(CHAM).withName("Cham").build(),
                    PlaceFixture.region()
                            .withId(ZURICH_REGION)
                            .withName("Zürich")
                            .withCode("CH-ZH")
                            .build(),
                    PlaceFixture.city()
                            .withId(PlaceFixture.ZURICH)
                            .withName("Zürich")
                            .withParentId(ZURICH_REGION)
                            .build(),
                    PlaceFixture.city()
                            .withId(WINTERTHUR)
                            .withName("Winterthur")
                            .withParentId(ZURICH_REGION)
                            .build(),
                    PlaceFixture.district().withId(OERLIKON).build(),
                    PlaceFixture.city()
                            .withId(BERN)
                            .withName("Bern")
                            .withParentId(PlaceFixture.SWITZERLAND)
                            .build(),
                    PlaceFixture.region()
                            .withId(VAUD)
                            .withName("Vaud")
                            .withCode("CH-VD")
                            .build(),
                    PlaceFixture.city()
                            .withId(LAUSANNE)
                            .withName("Lausanne")
                            .withParentId(VAUD)
                            .build()),
            List.of());

    private static PlaceSide resolved(String city, String... placeIds) {
        return PlaceSide.of(city, new AliasState.Resolved(List.of(placeIds)));
    }

    private static PlaceSide pending(String city) {
        return PlaceSide.of(city, new AliasState.Pending());
    }

    private static PlaceSide withoutPlace(String city) {
        return PlaceSide.of(city, new AliasState.NoPlace());
    }

    private static PlaceRelation between(PlaceSide one, PlaceSide other) {
        return PlaceRelation.between(one, other, TREE);
    }

    @Nested
    class Same {

        @Test
        void twoSpellingsOfOnePlace() {
            assertThat(between(resolved("Zürich", PlaceFixture.ZURICH), resolved("Zurich", PlaceFixture.ZURICH)))
                    .isEqualTo(PlaceRelation.SAME);
        }

        @Test
        void districtAndItsCity() {
            assertThat(between(resolved("Zürich-Oerlikon", OERLIKON), resolved("Zürich", PlaceFixture.ZURICH)))
                    .isEqualTo(PlaceRelation.SAME);
        }

        @Test
        void unrecognisedWithTheSameFirstPart() {
            assertThat(between(pending("Zurich, Zurich, Switzerland"), resolved("Zürich", PlaceFixture.ZURICH)))
                    .isEqualTo(PlaceRelation.SAME);
        }

        @Test
        void bothUnrecognisedWithTheSameKey() {
            assertThat(between(pending("8005 Zürich"), PlaceSide.of("Zurich", null)))
                    .isEqualTo(PlaceRelation.SAME);
        }

        @Test
        void severalPlacesOneInCommon_takesTheClosest() {
            assertThat(between(
                            resolved("Bern, Luzern und Zürich", BERN, PlaceFixture.ZURICH),
                            resolved("Zürich", PlaceFixture.ZURICH)))
                    .isEqualTo(PlaceRelation.SAME);
        }
    }

    @Nested
    class Contains {

        @Test
        void regionAndCityInIt() {
            assertThat(between(resolved("Vaud", VAUD), resolved("Lausanne", LAUSANNE)))
                    .isEqualTo(PlaceRelation.CONTAINS);
        }

        @Test
        void countryAndCityInIt() {
            assertThat(between(resolved("Bern", BERN), resolved("Switzerland", PlaceFixture.SWITZERLAND)))
                    .isEqualTo(PlaceRelation.CONTAINS);
        }
    }

    @Nested
    class Unknown {

        @Test
        void oneWithoutCity() {
            assertThat(between(PlaceSide.of(null, null), resolved("Bern", BERN)))
                    .isEqualTo(PlaceRelation.UNKNOWN);
        }

        @Test
        void oneRemote() {
            assertThat(between(PlaceSide.of("Remote", new AliasState.Remote()), resolved("Bern", BERN)))
                    .isEqualTo(PlaceRelation.UNKNOWN);
        }

        @Test
        void oneSpellingThatGetsNoPlace() {
            assertThat(between(withoutPlace("Opportunity"), resolved("Bern", BERN)))
                    .isEqualTo(PlaceRelation.UNKNOWN);
        }

        @Test
        void bothTheSameSpellingThatGetsNoPlace() {
            assertThat(between(withoutPlace("Opportunity"), withoutPlace("Opportunity")))
                    .isEqualTo(PlaceRelation.UNKNOWN);
        }
    }

    @Nested
    class SameRegion {

        @Test
        void twoCitiesOfOneRegion() {
            assertThat(between(resolved("Zürich", PlaceFixture.ZURICH), resolved("Winterthur", WINTERTHUR)))
                    .isEqualTo(PlaceRelation.SAME_REGION);
        }

        @Test
        void regionNamedLikeItsCityAndAnotherCity() {
            assertThat(between(resolved("Kanton Zug", PlaceFixture.ZUG), resolved("Cham", CHAM)))
                    .isEqualTo(PlaceRelation.SAME_REGION);
        }
    }

    @Nested
    class Unresolved {

        @Test
        void pendingAndAnotherKey() {
            assertThat(between(pending("Cham"), resolved("Zug", PlaceFixture.ZUG)))
                    .isEqualTo(PlaceRelation.UNRESOLVED);
        }

        @Test
        void unsureOrAmbiguousAndAnotherKey() {
            assertThat(between(
                            PlaceSide.of("Buchs", new AliasState.Ambiguous()),
                            PlaceSide.of("Somewhere", new AliasState.Unsure())))
                    .isEqualTo(PlaceRelation.UNRESOLVED);
        }
    }

    @Test
    void citiesOfDifferentRegions_areDifferent() {
        assertThat(between(resolved("Bern", BERN), resolved("Zürich", PlaceFixture.ZURICH)))
                .isEqualTo(PlaceRelation.DIFFERENT);
    }

    @ParameterizedTest
    @EnumSource(names = {"SAME", "CONTAINS", "UNKNOWN"})
    void allowsMerge_closeRelation_allows(PlaceRelation relation) {
        assertThat(relation.allowsMerge()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(names = {"SAME_REGION", "UNRESOLVED", "DIFFERENT"})
    void allowsMerge_distantRelation_refuses(PlaceRelation relation) {
        assertThat(relation.allowsMerge()).isFalse();
    }
}
