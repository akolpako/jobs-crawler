package io.github.akolpako.jobscrawler.application.place;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeTownFileSource;
import io.github.akolpako.jobscrawler.application.fake.FakeTownRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.fake.QueuedExecutor;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceCandidate;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceCandidateFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.TownFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.place.SpellingLease;
import io.github.akolpako.jobscrawler.domain.place.Town;
import io.github.akolpako.jobscrawler.domain.place.TownFile;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SpellingCandidatesTest {

    private static final Instant NOW = Instant.parse("2026-11-23T08:00:00Z");
    private static final SpellingLease BATCH = new SpellingLease("b1", Instant.parse("2026-11-23T08:30:00Z"));
    private static final int TEN = 10;
    private static final SourceCountries OF_SITES =
            new SourceCountries(Map.of("jobsch", Set.of("CH"), "hhru", Set.of("RU"), "benelux", Set.of("NL", "BE")));

    private final FakePlaceRepository places = new FakePlaceRepository();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeSourceConfigRepository sources = new FakeSourceConfigRepository();
    private final FakeTownRepository towns = new FakeTownRepository();
    private final FakeTownFileSource townFiles = new FakeTownFileSource();
    private final QueuedExecutor downloads = new QueuedExecutor();
    private final MutableClock clock = new MutableClock(NOW);
    private final SpellingQueue queue = new SpellingQueue(
            new PlaceStores(places, vacancies, sources),
            new TownFileService(new UserCountries(places, sources, OF_SITES), towns, townFiles, downloads, clock),
            OF_SITES,
            clock);

    @BeforeEach
    void searchInSwitzerlandAndRussia() {
        sources.replace(SourceConfigFixture.create().withId("jobsch").build());
        sources.replace(SourceConfigFixture.create().withId("hhru").build());
    }

    private void searchInBenelux() {
        sources.replace(SourceConfigFixture.create().withId("benelux").build());
    }

    private static PlaceCandidate limbourg() {
        return PlaceCandidateFixture.town()
                .withName("Limbourg")
                .withCountry("BE")
                .withRegion("BE-WAL", "Wallonia")
                .withPopulation(5612L)
                .build();
    }

    private static PlaceCandidateFixture dutchLimburg() {
        return PlaceCandidateFixture.region()
                .withName("Limburg")
                .withCountry("NL")
                .withRegion("NL-LI", "Limburg");
    }

    private List<PlaceCandidate> candidatesOf(String raw) {
        places.insertAlias(PlaceAliasFixture.create().unsaved().withRaw(raw).build());
        store(vacancies, VacancyFixture.create().withCity(raw));
        return queue.lease(BATCH, TEN).spellings().getFirst().candidates();
    }

    private void downloadedInSwitzerland(TownFixture... found) {
        towns.ready("CH", NOW, List.of(found).stream().map(TownFixture::build).toArray(Town[]::new));
    }

    private static TownFixture buchs(String id, String region, long population) {
        return TownFixture.create()
                .withId(id)
                .withName("Buchs")
                .withRegion(region)
                .withPopulation(population);
    }

    private Place stored(PlaceFixture fixture) {
        return places.insert(fixture.unsaved().build());
    }

    private Place storedRegion(String code, String name) {
        return storedRegion(code, name, stored(PlaceFixture.country()));
    }

    private Place storedRegion(String code, String name, Place country) {
        return stored(PlaceFixture.region().withCode(code).withName(name).withParentId(country.id()));
    }

    private Place storedCity(String name, Place parent) {
        return stored(PlaceFixture.city().withName(name).withParentId(parent.id()));
    }

    @Nested
    class Offered {

        @Test
        void lease_nameOfTwoCities_offersBothLargerFirst() {
            assertThat(candidatesOf("Киров"))
                    .containsExactly(
                            PlaceCandidateFixture.town()
                                    .withName("Kirov")
                                    .withCountry("RU")
                                    .withRegion("RU-KIR", "Kirov")
                                    .withPopulation(507155L)
                                    .build(),
                            PlaceCandidateFixture.town()
                                    .withName("Kirov")
                                    .withCountry("RU")
                                    .withRegion("RU-KLU", "Kaluga")
                                    .withPopulation(39319L)
                                    .build());
        }

        @Test
        void lease_villageOfADownloadedFile_isOfferedWithoutADownload() {
            downloadedInSwitzerland(TownFixture.create());

            assertThat(candidatesOf("Mägenwil"))
                    .containsExactly(PlaceCandidateFixture.town().build());
            assertThat(towns.findFiles()).extracting(TownFile::country).containsExactly("CH");
        }

        @ParameterizedTest
        @ValueSource(strings = {"Mägenwil", "Nowhere", "Berlin", "Москва", "Remote"})
        void lease_nameNotFoundOrDecided_offersNone(String raw) {
            assertThat(candidatesOf(raw)).isEmpty();
        }

        @Test
        void lease_moreThanFiveTowns_offersTheFiveLargest() {
            downloadedInSwitzerland(
                    buchs("1", "CH-ZH", 100),
                    buchs("2", "CH-AG", 600),
                    buchs("3", "CH-SG", 300),
                    buchs("4", "CH-LU", 500),
                    buchs("5", "CH-BE", 200),
                    buchs("6", "CH-TG", 400));

            assertThat(candidatesOf("Buchs"))
                    .extracting(PlaceCandidate::population)
                    .containsExactly(600L, 500L, 400L, 300L, 200L);
        }

        @Test
        void lease_namesakesOfOneRegion_offersTheLargest() {
            downloadedInSwitzerland(buchs("1", "CH-AG", 100), buchs("2", "CH-SG", 200), buchs("3", "CH-AG", 300));

            assertThat(candidatesOf("Buchs"))
                    .extracting(PlaceCandidate::region, PlaceCandidate::population)
                    .containsExactly(tuple("Aargau", 300L), tuple("Sankt Gallen", 200L));
        }

        @Test
        void lease_townWhoseOwnNameLeadsToALargerOne_isNotOffered() {
            downloadedInSwitzerland(
                    buchs("1", "CH-AG", 300), buchs("2", "CH-AG", 100).withOtherNames("Oberbuchs"));

            assertThat(candidatesOf("Oberbuchs")).isEmpty();
        }

        @Test
        void lease_townWithoutPeopleOrRegion_offersNeither() {
            downloadedInSwitzerland(TownFixture.create().withRegion(null).withPopulation(0));

            assertThat(candidatesOf("Mägenwil"))
                    .containsExactly(PlaceCandidateFixture.town()
                            .withoutRegion()
                            .withPopulation(null)
                            .build());
        }

        @Test
        void lease_nameOfATownAndARegion_offersTheRegionLastWithoutPeople() {
            searchInBenelux();

            assertThat(candidatesOf("Limburg"))
                    .containsExactly(limbourg(), dutchLimburg().build());
        }
    }

    @Nested
    class Stored {

        @Test
        void lease_townStoredInItsRegion_offersTheStoredPlace() {
            downloadedInSwitzerland(TownFixture.create());
            Place village = storedCity("Mägenwil", storedRegion("CH-AG", "Aargau"));

            assertThat(candidatesOf("Mägenwil"))
                    .containsExactly(
                            PlaceCandidateFixture.town().stored(village.id()).build());
        }

        @Test
        void lease_townKeptInAnotherRegion_offersTheStoredPlace() {
            downloadedInSwitzerland(TownFixture.create());
            Place village = storedCity("Mägenwil", storedRegion("CH-ZH", "Zürich"));

            assertThat(candidatesOf("Mägenwil"))
                    .containsExactly(
                            PlaceCandidateFixture.town().stored(village.id()).build());
        }

        @Test
        void lease_townKeptUnderItsCountry_offersTheStoredPlace() {
            downloadedInSwitzerland(TownFixture.create());
            Place village = storedCity("Mägenwil", stored(PlaceFixture.country()));

            assertThat(candidatesOf("Mägenwil"))
                    .containsExactly(
                            PlaceCandidateFixture.town().stored(village.id()).build());
        }

        @Test
        void lease_oneOfTwoNamesakesKeptInAnotherRegion_offersNeither() {
            downloadedInSwitzerland(buchs("1", "CH-AG", 200), buchs("2", "CH-SG", 100));
            storedCity("Buchs", storedRegion("CH-BE", "Bern"));

            assertThat(candidatesOf("Buchs")).isEmpty();
        }

        @Test
        void lease_oneNamesakeInItsRegionAndOneInAnother_offersBothStored() {
            downloadedInSwitzerland(buchs("1", "CH-AG", 200), buchs("2", "CH-SG", 100));
            Place switzerland = stored(PlaceFixture.country());
            Place inAargau = storedCity("Buchs", storedRegion("CH-AG", "Aargau", switzerland));
            Place moved = storedCity("Buchs", storedRegion("CH-BE", "Bern", switzerland));

            assertThat(candidatesOf("Buchs"))
                    .extracting(PlaceCandidate::path)
                    .containsExactly(List.of(PlaceStep.known(inAargau.id())), List.of(PlaceStep.known(moved.id())));
        }

        @Test
        void lease_oneOfTwoNamesakesKeptUnderTheCountry_isTheLargerOne() {
            downloadedInSwitzerland(buchs("1", "CH-AG", 200), buchs("2", "CH-SG", 100));
            Place kept = storedCity("Buchs", stored(PlaceFixture.country()));

            assertThat(candidatesOf("Buchs"))
                    .extracting(PlaceCandidate::path)
                    .containsExactly(
                            List.of(PlaceStep.known(kept.id())),
                            List.of(
                                    PlaceStep.country("CH"),
                                    PlaceStep.region("CH-SG", "Sankt Gallen"),
                                    PlaceStep.city("Buchs")));
        }

        @Test
        void lease_spellingOfOneRegionAndTheLargerNamesakeUnderTheCountry_offersTheTownOfTheRegionAsNew() {
            downloadedInSwitzerland(buchs("1", "CH-AG", 200), buchs("2", "CH-BE", 100));
            storedCity("Buchs", stored(PlaceFixture.country()));

            assertThat(candidatesOf("Buchs (Bern)"))
                    .extracting(PlaceCandidate::path)
                    .containsExactly(List.of(
                            PlaceStep.country("CH"), PlaceStep.region("CH-BE", "Bern"), PlaceStep.city("Buchs")));
        }

        @Test
        void lease_spellingOfOneRegionAndANamesakeKeptInAThird_offersNone() {
            downloadedInSwitzerland(buchs("1", "CH-AG", 200), buchs("2", "CH-BE", 100));
            storedCity("Buchs", storedRegion("CH-ZH", "Zürich"));

            assertThat(candidatesOf("Buchs (Bern)")).isEmpty();
        }

        @Test
        void lease_spellingOfOneRegionAndTheOtherNamesakeInItsOwn_offersTheMovedCity() {
            downloadedInSwitzerland(buchs("1", "CH-AG", 200), buchs("2", "CH-BE", 100));
            Place switzerland = stored(PlaceFixture.country());
            storedCity("Buchs", storedRegion("CH-AG", "Aargau", switzerland));
            Place moved = storedCity("Buchs", storedRegion("CH-ZH", "Zürich", switzerland));

            assertThat(candidatesOf("Buchs (Bern)"))
                    .extracting(PlaceCandidate::path)
                    .containsExactly(List.of(PlaceStep.known(moved.id())));
        }

        @Test
        void lease_doubtfulCityOfOneCountry_leavesItsNamesakeAbroad() {
            downloadedInSwitzerland(buchs("1", "CH-AG", 200), buchs("2", "CH-SG", 100));
            towns.ready("RU", NOW, buchs("3", "RU-KIR", 50).withCountry("RU").build());
            storedCity("Buchs", storedRegion("CH-BE", "Bern"));

            assertThat(candidatesOf("Buchs"))
                    .extracting(PlaceCandidate::country)
                    .containsExactly("RU");
        }

        @Test
        void lease_townKeptAsADistrict_offersTheStoredPlace() {
            downloadedInSwitzerland(TownFixture.create());
            Place lenzburg = storedCity("Lenzburg", storedRegion("CH-AG", "Aargau"));
            Place village = stored(PlaceFixture.district().withName("Mägenwil").withParentId(lenzburg.id()));

            assertThat(candidatesOf("Mägenwil"))
                    .containsExactly(
                            PlaceCandidateFixture.town().stored(village.id()).build());
        }

        @Test
        void lease_regionStored_offersTheStoredRegion() {
            searchInBenelux();
            Place netherlands = stored(PlaceFixture.country().withCode("NL").withName("Netherlands"));
            Place region = stored(
                    PlaceFixture.region().withCode("NL-LI").withName("Limburg").withParentId(netherlands.id()));

            assertThat(candidatesOf("Limburg"))
                    .containsExactly(
                            limbourg(), dutchLimburg().stored(region.id()).build());
        }

        @Test
        void lease_storedInARegionWhoseSmallTownsAreNotKnown_offersNoTownItMayBe() {
            storedCity("Buchs", storedRegion("CH-BE", "Bern"));

            assertThat(candidatesOf("Buchs")).isEmpty();
        }
    }

    @Nested
    class Answered {

        private void answerWithTheOnlyCandidateOf(String raw) {
            PlaceCandidate only = candidatesOf(raw).getFirst();
            queue.answer(
                    BATCH.batchId(),
                    List.of(new SpellingAnswer("magenwil", new PlaceAnswer.Located(List.of(only.path())))));
        }

        private List<Place> villages() {
            return places.findAll().stream()
                    .filter(place -> place.name().equals("Mägenwil"))
                    .toList();
        }

        @Test
        void answer_pathOfACandidateNotStored_storesItInItsRegion() {
            downloadedInSwitzerland(TownFixture.create());
            Place aargau = storedRegion("CH-AG", "Aargau");

            answerWithTheOnlyCandidateOf("Mägenwil");

            assertThat(villages()).singleElement().satisfies(village -> {
                assertThat(village.parentId()).isEqualTo(aargau.id());
                assertThat(places.getAlias("magenwil").state())
                        .isEqualTo(new AliasState.Resolved(List.of(village.id())));
            });
        }

        @ParameterizedTest
        @ValueSource(strings = {"CH-AG", "CH-ZH"})
        void answer_pathOfACandidateStoredInAnyRegion_takesTheStoredPlace(String region) {
            downloadedInSwitzerland(TownFixture.create());
            Place village = storedCity("Mägenwil", storedRegion(region, "Region"));

            answerWithTheOnlyCandidateOf("Mägenwil");

            assertThat(villages()).containsExactly(village);
            assertThat(places.getAlias("magenwil").state()).isEqualTo(new AliasState.Resolved(List.of(village.id())));
        }
    }
}
