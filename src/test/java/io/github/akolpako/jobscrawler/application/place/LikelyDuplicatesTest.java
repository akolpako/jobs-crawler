package io.github.akolpako.jobscrawler.application.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeTownRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingPlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.TownFixture;
import io.github.akolpako.jobscrawler.domain.place.AliasState.AliasKind;
import io.github.akolpako.jobscrawler.domain.place.Cities;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.place.Town;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

class LikelyDuplicatesTest {

    private static final Instant NOW = Instant.parse("2026-12-24T08:00:00Z");
    private static final String PAIRS = "io.github.akolpako.jobscrawler.application.place.LikelyDuplicatesTest#";
    private static final String NO_REGION = "CH";

    private final FakePlaceRepository places = new FakePlaceRepository();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeSourceConfigRepository sources = new FakeSourceConfigRepository();
    private final FakeTownRepository towns = new FakeTownRepository();
    private final MutableClock clock = new MutableClock(NOW);

    @BeforeEach
    void switzerlandWithItsRegions() {
        Place switzerland = places.insert(PlaceFixture.country().unsaved().build());
        Stream.of("CH-ZH", "CH-TG", "CH-AG", "CH-SG", "CH-ZG")
                .forEach(code -> places.insert(PlaceFixture.region()
                        .unsaved()
                        .withParentId(switzerland.id())
                        .withCode(code)
                        .withName("Region " + code.substring(3))
                        .build()));
    }

    static Stream<Arguments> differentTowns() {
        return Stream.of(
                Arguments.of(new Spot("CH-ZH", "Urdorf"), new Spot("CH-TG", "Aadorf")),
                Arguments.of(new Spot("CH-AG", "Buchs"), new Spot("CH-SG", "Buchs")));
    }

    static Stream<Arguments> maybeOneTown() {
        return Stream.of(
                Arguments.of(new Spot("CH-ZH", "Urdorf"), new Spot("CH-ZH", "Urdorff")),
                Arguments.of(new Spot("CH-ZG", "Cham"), new Spot(NO_REGION, "Cham")),
                Arguments.of(new Spot("CH-ZG", "Cham"), new Spot("CH-ZH", "Cham")),
                Arguments.of(new Spot("CH-AG", "Buchs"), new Spot(NO_REGION, "Buchs")),
                Arguments.of(new Spot(NO_REGION, "Buchs"), new Spot("CH-AG", "Buchs")),
                Arguments.of(new Spot(NO_REGION, "Buchs"), new Spot("CH-SG", "Buchs")));
    }

    private abstract class EveryDirectory {

        @ParameterizedTest
        @MethodSource(PAIRS + "differentTowns")
        void create_anotherTownOfTheDirectory_isNotMarked(Spot stored, Spot added) {
            city(stored);

            Place created = create(added, Actor.AGENT);

            assertThat(created.possibleDuplicateOf()).isNull();
        }

        @ParameterizedTest
        @MethodSource(PAIRS + "maybeOneTown")
        void create_maybeTheStoredTown_isMarked(Spot stored, Spot added) {
            Place first = city(stored);

            Place created = create(added, Actor.AGENT);

            assertThat(created.possibleDuplicateOf()).isEqualTo(first.id());
        }

        @ParameterizedTest
        @EnumSource(Actor.class)
        void create_mostSimilarIsAnotherTown_marksTheNextSimilarOne(Actor by) {
            city(new Spot("CH-AG", "Buchs"));
            Place misspelt = city(new Spot("CH-SG", "Buchss"));

            Place created = create(new Spot("CH-SG", "Buchs"), by);

            assertThat(created.possibleDuplicateOf()).isEqualTo(misspelt.id());
        }

        @ParameterizedTest
        @MethodSource(PAIRS + "differentTowns")
        void correct_markBetweenDifferentTowns_isTakenOff(Spot stored, Spot marked) {
            Place place = marked(marked, city(stored));

            correct(places);

            assertThat(places.get(place.id()))
                    .usingRecursiveComparison()
                    .ignoringFields("version")
                    .isEqualTo(place.likely(null));
        }

        @ParameterizedTest
        @MethodSource(PAIRS + "maybeOneTown")
        void correct_markOfMaybeOneTown_stays(Spot stored, Spot marked) {
            Place place = marked(marked, city(stored));

            correct(places);

            assertThat(places.get(place.id())).isEqualTo(place);
        }
    }

    @Nested
    class CitiesOfTheServer extends EveryDirectory {}

    @Nested
    class DownloadedTowns extends EveryDirectory {

        @BeforeEach
        void download() {
            downloadSwitzerland();
        }

        @Test
        void create_villagesOfOneNameInTwoRegions_isNotMarked() {
            city(new Spot("CH-AG", "Buchs"));

            Place created = create(new Spot("CH-ZH", "Buchs"), Actor.USER);

            assertThat(created.possibleDuplicateOf()).isNull();
        }
    }

    @Nested
    class VillageTheServerLearnsLater {

        private Place village;

        @BeforeEach
        void markedVillage() {
            village = marked(new Spot("CH-ZH", "Buchs"), city(new Spot("CH-AG", "Buchs")));
        }

        @Test
        void correct_townsNotDownloaded_keepsTheMark() {
            correct(places);

            assertThat(places.get(village.id())).isEqualTo(village);
        }

        @Test
        void correct_townsDownloaded_takesTheMarkOff() {
            correct(places);
            downloadSwitzerland();

            correct(places);

            assertThat(places.get(village.id()).possibleDuplicateOf()).isNull();
        }
    }

    @Test
    void create_townOfUnknownRegion_provesNothing() {
        towns.ready(
                "CH",
                NOW,
                TownFixture.create()
                        .withId("urdorf")
                        .withName("Urdorf")
                        .withRegion(null)
                        .build(),
                TownFixture.create()
                        .withId("aadorf")
                        .withName("Aadorf")
                        .withRegion("CH-TG")
                        .build());
        Place urdorf = city(new Spot("CH-ZH", "Urdorf"));

        Place created = create(new Spot("CH-TG", "Aadorf"), Actor.AGENT);

        assertThat(created.possibleDuplicateOf()).isEqualTo(urdorf.id());
    }

    @Nested
    class Correct {

        private Place urdorf;
        private Place aadorf;

        @BeforeEach
        void twoTownsMarkedAsOne() {
            urdorf = city(new Spot("CH-ZH", "Urdorf"));
            aadorf = marked(new Spot("CH-TG", "Aadorf"), urdorf);
        }

        @Test
        void correct_repeated_changesNothing() {
            correct(places);
            List<Place> corrected = places.findAll();

            correct(places);

            assertThat(places.findAll()).isEqualTo(corrected);
        }

        @Test
        void correct_similarPlacesWithoutAMark_getNone() {
            Place cham = city(new Spot("CH-ZG", "Cham"));
            Place other = city(new Spot(NO_REGION, "Cham"));

            correct(places);

            assertThat(List.of(places.get(cham.id()), places.get(other.id()))).containsExactly(cham, other);
        }

        @Test
        void correct_anotherSimilarPlaceMadeEarlier_isMarkedInstead() {
            Place misspelt = places.insert(at(new Spot("CH-TG", "Aadorff"))
                    .withCreatedAt(PlaceFixture.CREATED_AT.minus(Duration.ofDays(1)))
                    .build());

            correct(places);

            assertThat(places.get(aadorf.id()).possibleDuplicateOf()).isEqualTo(misspelt.id());
        }

        @Test
        void correct_similarPlaceMadeLaterTheUserToldApart_isNotMarkedInstead() {
            places.insert(at(new Spot("CH-TG", "Aadorff"))
                    .withCreatedAt(PlaceFixture.CREATED_AT.plus(Duration.ofDays(1)))
                    .build());

            correct(places);

            assertThat(places.get(aadorf.id()).possibleDuplicateOf()).isNull();
        }

        @Test
        void correct_anotherInstanceWritesFirst_isCorrectedOnItsCopy() {
            correct(new AnotherInstanceWritesFirst(places, UnaryOperator.identity()));

            assertThat(places.get(aadorf.id()).possibleDuplicateOf()).isNull();
        }

        @Test
        void correct_userRenamesThePlaceMeanwhile_keepsTheMark() {
            Place thurgau = places.get(aadorf.parentId());

            correct(new AnotherInstanceWritesFirst(places, place -> place.edited("Urdorff", thurgau)));

            assertThat(places.get(aadorf.id()))
                    .extracting(Place::name, Place::possibleDuplicateOf)
                    .containsExactly("Urdorff", urdorf.id());
        }

        @Test
        void correct_onePlaceKeepsLosingToOthers_correctsTheRest() {
            Place buchs = marked(new Spot("CH-SG", "Buchs"), city(new Spot("CH-AG", "Buchs")));

            correct(new AlwaysChanged(places, aadorf.id()));

            assertThat(places.get(buchs.id()).possibleDuplicateOf()).isNull();
        }

        @Test
        void correct_storeRefusesTheWrite_failsNothing() {
            assertThatCode(() -> correct(new WritesDown(places))).doesNotThrowAnyException();
        }

        @Test
        void correct_spellingsCannotBeRead_isDoneAnyway() {
            correct(new SpellingsDown(places));

            assertThat(places.get(aadorf.id()).possibleDuplicateOf()).isNull();
        }
    }

    private Place create(Spot spot, Actor by) {
        PlaceService service = new PlaceService(
                new PlaceStores(places, vacancies, sources),
                towns.downloads(places, clock),
                new SourceNames(Map.of()),
                clock);
        return service.create(List.of(PlaceStep.known(parentId(spot)), PlaceStep.city(spot.name())), by);
    }

    private void correct(PlaceRepository stored) {
        new SpellingRecognition(
                        new PlaceStores(stored, vacancies, sources),
                        towns.downloads(stored, clock),
                        new SourceCountries(Map.of()),
                        clock)
                .recognizeWaiting();
    }

    private void downloadSwitzerland() {
        Stream<Town> cities =
                Stream.of("urdorf", "aadorf", "buchs", "cham").flatMap(key -> Cities.named("CH", key).stream());
        Town village = TownFixture.create()
                .withId("buchs-zh")
                .withName("Buchs")
                .withRegion("CH-ZH")
                .build();
        towns.ready("CH", NOW, Stream.concat(cities, Stream.of(village)).toArray(Town[]::new));
    }

    private Place city(Spot spot) {
        return places.insert(at(spot).build());
    }

    private Place marked(Spot spot, Place other) {
        return places.insert(at(spot).withPossibleDuplicateOf(other.id()).build());
    }

    private PlaceFixture at(Spot spot) {
        return PlaceFixture.city().unsaved().withParentId(parentId(spot)).withName(spot.name());
    }

    private String parentId(Spot spot) {
        return places.findAll().stream()
                .filter(place -> place.kind() != PlaceKind.CITY)
                .filter(place -> spot.parentCode().equals(place.code()))
                .map(Place::id)
                .findFirst()
                .orElseThrow();
    }

    private record Spot(String parentCode, String name) {}

    private static final class AnotherInstanceWritesFirst extends ForwardingPlaceRepository {

        private final FakePlaceRepository places;
        private final UnaryOperator<Place> change;
        private boolean written;

        AnotherInstanceWritesFirst(FakePlaceRepository places, UnaryOperator<Place> change) {
            super(places);
            this.places = places;
            this.change = change;
        }

        @Override
        public Place update(Place place) {
            if (!written) {
                written = true;
                places.update(change.apply(places.get(place.id())));
            }
            return places.update(place);
        }
    }

    private static final class AlwaysChanged extends ForwardingPlaceRepository {

        private final FakePlaceRepository places;
        private final String id;

        AlwaysChanged(FakePlaceRepository places, String id) {
            super(places);
            this.places = places;
            this.id = id;
        }

        @Override
        public Place update(Place place) {
            if (id.equals(place.id())) {
                places.update(places.get(id));
            }
            return places.update(place);
        }
    }

    private static final class WritesDown extends ForwardingPlaceRepository {

        WritesDown(FakePlaceRepository places) {
            super(places);
        }

        @Override
        public Place update(Place place) {
            throw new IllegalStateException("places are down");
        }
    }

    private static final class SpellingsDown extends ForwardingPlaceRepository {

        SpellingsDown(FakePlaceRepository places) {
            super(places);
        }

        @Override
        public List<PlaceAlias> findAliasesByKind(Collection<AliasKind> kinds) {
            throw new IllegalStateException("spellings are down");
        }
    }
}
