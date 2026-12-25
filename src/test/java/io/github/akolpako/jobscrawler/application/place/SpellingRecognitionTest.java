package io.github.akolpako.jobscrawler.application.place;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeTownFileSource;
import io.github.akolpako.jobscrawler.application.fake.FakeTownRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingPlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.fake.QueuedExecutor;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.config.SourceLocation;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.AliasState.AliasKind;
import io.github.akolpako.jobscrawler.domain.place.Cities;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import io.github.akolpako.jobscrawler.domain.place.SpellingLease;
import io.github.akolpako.jobscrawler.domain.place.Town;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class SpellingRecognitionTest {

    private static final Instant NOW = Instant.parse("2026-11-23T08:00:00Z");
    private static final String WAITS = "waits";
    private static final SourceCountries OF_SITES =
            new SourceCountries(Map.of("jobsch", Set.of("CH"), "hhru", Set.of("RU")));

    private final FakePlaceRepository places = new FakePlaceRepository();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeSourceConfigRepository sources = new FakeSourceConfigRepository();
    private final FakeTownRepository towns = new FakeTownRepository();
    private final FakeTownFileSource townFiles = new FakeTownFileSource();
    private final QueuedExecutor downloads = new QueuedExecutor();
    private final MutableClock clock = new MutableClock(NOW);

    @BeforeEach
    void searchInSwitzerlandAndRussia() {
        source("jobsch");
        source("hhru");
    }

    private SpellingRecognition recognition(PlaceRepository usedPlaces) {
        TownFileService files =
                new TownFileService(new UserCountries(places, sources, OF_SITES), towns, townFiles, downloads, clock);
        return new SpellingRecognition(new PlaceStores(usedPlaces, vacancies, sources), files, OF_SITES, clock);
    }

    private void source(String id, SourceLocation... locations) {
        sources.replace(
                SourceConfigFixture.create().withId(id).withLocations(locations).build());
    }

    private PlaceAlias stored(PlaceAliasFixture spelling) {
        return places.insertAlias(spelling.unsaved().build());
    }

    private String recognized(String raw) {
        String key = stored(PlaceAliasFixture.create().withRaw(raw)).key();
        recognition(places).recognizeWaiting();
        return placeOf(key);
    }

    private String placeOf(String key) {
        PlaceTree tree = new PlaceTree(places.findAll(), List.of());
        String path = places.getAlias(key).state().placeIds().stream()
                .flatMap(id -> tree.path(places.get(id)).reversed().stream())
                .map(place -> place.kind() + " " + place.name())
                .collect(Collectors.joining(", "));
        return path.isEmpty() ? WAITS : path;
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Москва          | COUNTRY Russia, REGION Moscow, CITY Moscow
            Санкт-Петербург | COUNTRY Russia, REGION Saint Petersburg, CITY Saint Petersburg
            Zürich          | COUNTRY Switzerland, REGION Zürich, CITY Zürich
            Aargau          | COUNTRY Switzerland, REGION Aargau
            Basel, Basel, Switzerland     | COUNTRY Switzerland, REGION Basel-Stadt, CITY Basel
            Buchs, Aargau, Switzerland    | COUNTRY Switzerland, REGION Aargau, CITY Buchs
            Одинцово (Московская область) | COUNTRY Russia, REGION Moscow Province, CITY Odintsovo
            Freiburg, Dresden, Germany    | waits
            Киров           | waits
            Берлин          | waits
            """)
    void recognizeWaiting_spelling_getsThePathOfItsPlace(String raw, String place) {
        assertThat(recognized(raw)).isEqualTo(place);
    }

    @Test
    void recognizeWaiting_townStoredUnderAnotherRegion_waits() {
        Place switzerland = places.insert(PlaceFixture.country().unsaved().build());
        Place bern = places.insert(PlaceFixture.region()
                .unsaved()
                .withParentId(switzerland.id())
                .withCode("CH-BE")
                .withName("Bern")
                .build());
        places.insert(PlaceFixture.city()
                .unsaved()
                .withParentId(bern.id())
                .withName("Zürich")
                .build());

        assertThat(recognized("Zürich")).isEqualTo(WAITS);
    }

    @Test
    void recognizeWaiting_townFileReadyLater_isRecognizedThen() {
        String key = stored(PlaceAliasFixture.create().withRaw("Luzern")).key();
        sources.replace(SourceConfigFixture.create().withId("hhru").disabled().build());
        recognition(places).recognizeWaiting();
        towns.ready("CH", NOW, Cities.named("CH", "luzern").toArray(Town[]::new));

        recognition(places).recognizeWaiting();

        assertThat(placeOf(key)).isEqualTo("COUNTRY Switzerland, REGION Luzern, CITY Luzern");
    }

    @Test
    void recognizeWaiting_nameOfAForeignCity_requestsNoFileOfItsCountry() {
        stored(PlaceAliasFixture.create().withRaw("Berlin"));
        stored(PlaceAliasFixture.create().withRaw("Zürich"));

        recognition(places).recognizeWaiting();
        downloads.runAll();

        assertThat(townFiles.requested()).containsExactly("CH");
    }

    @Nested
    class CountriesOfSearch {

        private static final String IN_SWITZERLAND = "COUNTRY Switzerland, REGION Zürich, CITY Zürich";

        @BeforeEach
        void noSource() {
            sources.replace(
                    SourceConfigFixture.create().withId("jobsch").disabled().build());
            sources.replace(
                    SourceConfigFixture.create().withId("hhru").disabled().build());
        }

        @Test
        void recognizeWaiting_onlySourceIsSwitchedOff_waits() {
            assertThat(recognized("Zürich")).isEqualTo(WAITS);
        }

        @Test
        void recognizeWaiting_countryIsStoredButNotSearched_waits() {
            places.insert(PlaceFixture.country().unsaved().withBy(Actor.USER).build());

            assertThat(recognized("Zürich")).isEqualTo(WAITS);
        }

        @Test
        void recognizeWaiting_siteOfTheWorldWithALocation_searchesInItsCountry() {
            Place switzerland = places.insert(PlaceFixture.country().unsaved().build());
            source("linkedin", new SourceLocation("Schweiz", switzerland.id()));

            assertThat(recognized("Zürich")).isEqualTo(IN_SWITZERLAND);
        }

        @Test
        void recognizeWaiting_siteOfTheWorldWithoutLocations_waits() {
            source("linkedin");

            assertThat(recognized("Zürich")).isEqualTo(WAITS);
        }
    }

    @Nested
    class PossibleDuplicates {

        @ParameterizedTest
        @CsvSource({"Омск, Томск", "Казань, Рязань"})
        void recognizeWaiting_twoCitiesOfSimilarNames_areNoDuplicates(String one, String other) {
            stored(PlaceAliasFixture.create().withRaw(one));
            stored(PlaceAliasFixture.create().withRaw(other));

            recognition(places).recognizeWaiting();

            assertThat(places.findAll())
                    .filteredOn(place -> place.kind() == PlaceKind.CITY)
                    .hasSize(2)
                    .extracting(Place::possibleDuplicateOf)
                    .containsOnlyNulls();
        }

        @Test
        void recognizeWaiting_similarCityTheDirectoryLacks_mayBeADuplicate() {
            Place russia = places.insert(PlaceFixture.country()
                    .unsaved()
                    .withCode("RU")
                    .withName("Russia")
                    .build());
            Place misspelt = places.insert(PlaceFixture.city()
                    .unsaved()
                    .withParentId(russia.id())
                    .withName("Omskk")
                    .build());

            recognized("Омск");

            assertThat(places.findAll())
                    .filteredOn(place -> place.name().equals("Omsk") && place.kind() == PlaceKind.CITY)
                    .extracting(Place::possibleDuplicateOf)
                    .containsExactly(misspelt.id());
        }
    }

    @Nested
    class DecidedOrHeld {

        static Stream<PlaceAliasFixture> untouched() {
            return Stream.of(
                    PlaceAliasFixture.create().unsure(),
                    PlaceAliasFixture.create().ambiguous(),
                    PlaceAliasFixture.create().remote(),
                    PlaceAliasFixture.create().noPlace(),
                    PlaceAliasFixture.create().resolved("place-agent"),
                    PlaceAliasFixture.create().resolvedByUser("place-user"),
                    PlaceAliasFixture.create().waitingByUser(),
                    PlaceAliasFixture.create().leased("batch-1", NOW.plus(Duration.ofMinutes(1))));
        }

        @ParameterizedTest
        @MethodSource("untouched")
        void recognizeWaiting_decidedOrHeld_staysAsItIs(PlaceAliasFixture spelling) {
            PlaceAlias before = stored(spelling.withRaw("Zürich"));

            recognition(places).recognizeWaiting();

            assertThat(places.getAlias("zurich")).isEqualTo(before);
        }

        @Test
        void recognizeWaiting_leaseRanOut_isRecognized() {
            stored(PlaceAliasFixture.create().withRaw("Zürich").leased("batch-1", NOW.minusSeconds(1)));

            recognition(places).recognizeWaiting();

            assertThat(placeOf("zurich")).isEqualTo("COUNTRY Switzerland, REGION Zürich, CITY Zürich");
        }

        @Test
        void recognizeWaiting_agentTakesTheSpellingMeanwhile_leavesItToTheBatch() {
            stored(PlaceAliasFixture.create().withRaw("Zürich"));

            recognition(new AgentTakesItFirst(places)).recognizeWaiting();

            assertThat(places.getAlias("zurich").leasedTo("batch-1", NOW)).isTrue();
        }
    }

    @Test
    void recognizeWaiting_vacanciesOfTheSpelling_getThePlace() {
        Vacancy vacancy = store(vacancies, VacancyFixture.create().withCity("Zürich"));
        stored(PlaceAliasFixture.create().withRaw("Zürich"));

        recognition(places).recognizeWaiting();

        VacancyAssert.assertThat(vacancies.get(vacancy))
                .hasPlaces(places.getAlias("zurich").state().placeIds().toArray(String[]::new));
        assertThat(places.getAlias("zurich")).extracting(PlaceAlias::by).isEqualTo(Actor.SYSTEM);
    }

    @Test
    void recognizeWaiting_twoNamesOfOneCity_giveOnePlace() {
        stored(PlaceAliasFixture.create().withRaw("Москва"));
        stored(PlaceAliasFixture.create().withRaw("Moscow"));

        recognition(places).recognizeWaiting();

        assertThat(places.getAlias("moscow").state())
                .isEqualTo(places.getAlias("москва").state())
                .isNotEqualTo(new AliasState.Pending());
    }

    @Test
    void recognizeWaiting_repeated_changesNothing() {
        stored(PlaceAliasFixture.create().withRaw("Zürich"));
        stored(PlaceAliasFixture.create().withRaw("Киров"));
        recognition(places).recognizeWaiting();
        List<Place> placesBefore = places.findAll();
        List<PlaceAlias> spellingsBefore = places.findAliasesByKind(EnumSet.allOf(AliasKind.class));
        clock.advance(Duration.ofDays(1));

        recognition(places).recognizeWaiting();

        assertThat(places.findAll()).isEqualTo(placesBefore);
        assertThat(places.findAliasesByKind(EnumSet.allOf(AliasKind.class))).isEqualTo(spellingsBefore);
    }

    @Test
    void recognizeWaiting_storeIsDown_leavesTheSpellingsWaiting() {
        SpellingRecognition recognition = recognition(new StoreDown(places));

        assertThatCode(recognition::recognizeWaiting).doesNotThrowAnyException();
    }

    private static final class AgentTakesItFirst extends ForwardingPlaceRepository {

        private final FakePlaceRepository places;

        AgentTakesItFirst(FakePlaceRepository places) {
            super(places);
            this.places = places;
        }

        @Override
        public PlaceAlias updateAlias(PlaceAlias alias) {
            PlaceAlias current = places.getAlias(alias.key());
            if (current.free(NOW)) {
                places.updateAlias(current.lease(new SpellingLease("batch-1", NOW.plus(Duration.ofMinutes(1))), NOW));
            }
            return places.updateAlias(alias);
        }
    }

    private static final class StoreDown extends ForwardingPlaceRepository {

        StoreDown(FakePlaceRepository places) {
            super(places);
        }

        @Override
        public List<PlaceAlias> findAliasesByKind(Collection<AliasKind> kinds) {
            throw new IllegalStateException("places are down");
        }
    }
}
