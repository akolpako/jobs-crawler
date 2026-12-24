package io.github.akolpako.jobscrawler.application.place;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeTownRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingBatch;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingOutcome;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingTask;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.config.SourceLocation;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.place.SpellingLease;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SpellingQueueTest {

    private static final Instant NOW = Instant.parse("2026-11-23T08:00:00Z");
    private static final Duration LEASE = Duration.ofMinutes(30);
    private static final SpellingLease BATCH_ONE = new SpellingLease("b1", NOW.plus(LEASE));
    private static final SpellingLease BATCH_TWO = new SpellingLease("b2", NOW.plus(LEASE));
    private static final int TEN = 10;

    private final FakePlaceRepository places = new FakePlaceRepository();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeSourceConfigRepository sources = new FakeSourceConfigRepository();
    private final MutableClock clock = new MutableClock(NOW);
    private final SpellingQueue queue = new SpellingQueue(
            new PlaceStores(places, vacancies, sources),
            new FakeTownRepository().downloads(places, clock),
            new SourceCountries(Map.of()),
            clock);

    private PlaceAlias spelling(PlaceAliasFixture fixture) {
        return places.insertAlias(fixture.unsaved().build());
    }

    private PlaceAlias waiting(String raw) {
        return spelling(PlaceAliasFixture.create().withRaw(raw));
    }

    private Vacancy vacancyIn(String id, String city) {
        return store(vacancies, VacancyFixture.create().withIdAndSource(id).withCity(city));
    }

    private Place stored(PlaceFixture fixture) {
        return places.insert(fixture.unsaved().build());
    }

    private Place countryWithCity(String code, String name, String city) {
        Place country = stored(PlaceFixture.country().withCode(code).withName(name));
        stored(PlaceFixture.city().withName(city).withParentId(country.id()));
        return country;
    }

    private static List<String> keys(SpellingBatch batch) {
        return batch.spellings().stream().map(task -> task.spelling().key()).toList();
    }

    private static List<String> names(SpellingBatch batch) {
        return batch.known().stream().map(Place::name).toList();
    }

    private static SpellingAnswer locatedIn(String key, PlaceStep... path) {
        return new SpellingAnswer(key, new PlaceAnswer.Located(List.of(List.of(path))));
    }

    @Nested
    class Lease {

        @Test
        void lease_severalSpellings_mostNamedFirst() {
            waiting("Zug");
            waiting("Bern");
            vacancyIn("v1", "Zug");
            vacancyIn("v2", "Bern");
            vacancyIn("v3", "Bern");

            SpellingBatch batch = queue.lease(BATCH_ONE, TEN);

            assertThat(batch.spellings())
                    .extracting(task -> task.spelling().key(), SpellingTask::vacancies)
                    .containsExactly(tuple("bern", 2L), tuple("zug", 1L));
        }

        @Test
        void lease_spelling_isHeldByTheBatch() {
            waiting("Zug");
            vacancyIn("v1", "Zug");

            queue.lease(BATCH_ONE, TEN);

            assertThat(places.getAlias("zug").state()).isEqualTo(new AliasState.Pending(BATCH_ONE));
        }

        @Test
        void lease_example_isTheLatestComparedVacancy() {
            waiting("Zug");
            vacancyIn("v1", "Zug");
            Vacancy latest = vacancyIn("v2", "Zug");
            store(
                    vacancies,
                    VacancyFixture.create()
                            .withIdAndSource("v3")
                            .withCity("Zug")
                            .titleRejected("junior"));

            SpellingBatch batch = queue.lease(BATCH_ONE, TEN);

            assertThat(batch.spellings())
                    .singleElement()
                    .extracting(task -> task.example().id())
                    .isEqualTo(latest.id());
        }

        @Test
        void lease_onlyTitleRejectedAndBlockedVacancies_isLeftOut() {
            waiting("Zug");
            store(
                    vacancies,
                    VacancyFixture.create()
                            .withIdAndSource("v1")
                            .withCity("Zug")
                            .titleRejected("junior"));
            store(
                    vacancies,
                    VacancyFixture.create()
                            .withIdAndSource("v2")
                            .withCity("Zug")
                            .companyBlocked());

            SpellingBatch batch = queue.lease(BATCH_ONE, TEN);

            assertThat(batch).isEqualTo(SpellingBatch.NONE);
        }

        @Test
        void lease_heldByAnotherBatch_isLeftOut() {
            waiting("Zug");
            vacancyIn("v1", "Zug");
            queue.lease(BATCH_ONE, TEN);

            SpellingBatch second = queue.lease(BATCH_TWO, TEN);

            assertThat(second.spellings()).isEmpty();
        }

        @Test
        void lease_leaseRanOut_isHandedOutAgain() {
            waiting("Zug");
            vacancyIn("v1", "Zug");
            queue.lease(BATCH_ONE, TEN);
            clock.advance(LEASE);

            SpellingBatch second =
                    queue.lease(new SpellingLease("b2", clock.instant().plus(LEASE)), TEN);

            assertThat(keys(second)).containsExactly("zug");
        }

        @Test
        void lease_marked_isLeftOut() {
            spelling(PlaceAliasFixture.create().withRaw("Zug").unsure());
            vacancyIn("v1", "Zug");

            SpellingBatch batch = queue.lease(BATCH_ONE, TEN);

            assertThat(batch.spellings()).isEmpty();
        }

        @Test
        void lease_spellingThatGetsNoPlace_isLeftOut() {
            spelling(PlaceAliasFixture.create().withRaw("Opportunity").noPlace());
            vacancyIn("v1", "Opportunity");

            SpellingBatch batch = queue.lease(BATCH_ONE, TEN);

            assertThat(batch).isEqualTo(SpellingBatch.NONE);
        }

        @Test
        void lease_moreThanTheLimit_takesTheLimit() {
            waiting("Zug");
            waiting("Bern");
            vacancyIn("v1", "Zug");
            vacancyIn("v2", "Bern");

            SpellingBatch batch = queue.lease(BATCH_ONE, 1);

            assertThat(keys(batch)).containsExactly("bern");
        }

        @Test
        void lease_excludedKey_isLeftOutAndStaysFree() {
            waiting("Zug");
            waiting("Bern");
            vacancyIn("v1", "Zug");
            vacancyIn("v2", "Bern");

            SpellingBatch batch = queue.lease(BATCH_ONE, TEN, Set.of("bern"));

            assertThat(keys(batch)).containsExactly("zug");
            assertThat(places.getAlias("bern").state()).isEqualTo(new AliasState.Pending(null));
        }
    }

    @Nested
    class Known {

        @Test
        void lease_spellingNamesCountry_knowsThePlacesOfThatCountry() {
            countryWithCity("CH", "Switzerland", "Zürich");
            countryWithCity("DE", "Germany", "Lörrach");
            waiting("Rüti, Zurich, Switzerland");
            vacancyIn("v1", "Rüti, Zurich, Switzerland");

            SpellingBatch batch = queue.lease(BATCH_ONE, TEN);

            assertThat(names(batch)).containsExactly("Zürich");
        }

        @Test
        void lease_noCountryNamed_knowsThePlacesOfTheSourcesCountries() {
            countryWithCity("CH", "Switzerland", "Zürich");
            countryWithCity("DE", "Germany", "Lörrach");
            sources.save(SourceConfigFixture.create().withLocations("Germany").build());
            waiting("Freiburg");
            vacancyIn("v1", "Freiburg");

            SpellingBatch batch = queue.lease(BATCH_ONE, TEN);

            assertThat(names(batch)).containsExactly("Lörrach");
        }

        @Test
        void lease_sourceLocationOfAMarkedSpelling_knowsThePlacesOfItsCountry() {
            Place switzerland = countryWithCity("CH", "Switzerland", "Zürich");
            countryWithCity("DE", "Germany", "Lörrach");
            spelling(PlaceAliasFixture.create().withRaw("Schweizerland").resolved(switzerland.id()));
            sources.save(
                    SourceConfigFixture.create().withLocations("Schweizerland").build());
            waiting("Bern");
            vacancyIn("v1", "Bern");

            SpellingBatch batch = queue.lease(BATCH_ONE, TEN);

            assertThat(names(batch)).containsExactly("Zürich");
        }

        @Test
        void lease_sourceLocationLinkedToAPlace_knowsThePlacesOfItsCountry() {
            countryWithCity("CH", "Switzerland", "Zürich");
            Place germany = countryWithCity("DE", "Germany", "Lörrach");
            sources.save(SourceConfigFixture.create()
                    .withLocations(new SourceLocation("Switzerland", germany.id()))
                    .build());
            waiting("Freiburg");
            vacancyIn("v1", "Freiburg");

            SpellingBatch batch = queue.lease(BATCH_ONE, TEN);

            assertThat(names(batch)).containsExactly("Lörrach");
        }

        @Test
        void lease_noCountryFound_knowsEveryPlaceBelowACountry() {
            countryWithCity("CH", "Switzerland", "Zürich");
            countryWithCity("DE", "Germany", "Lörrach");
            waiting("Bern");
            vacancyIn("v1", "Bern");

            SpellingBatch batch = queue.lease(BATCH_ONE, TEN);

            assertThat(names(batch)).containsExactlyInAnyOrder("Zürich", "Lörrach");
        }

        @Test
        void lease_noSpelling_knowsNoPlace() {
            countryWithCity("CH", "Switzerland", "Zürich");

            SpellingBatch batch = queue.lease(BATCH_ONE, TEN);

            assertThat(batch.known()).isEmpty();
        }
    }

    @Nested
    class Answer {

        @Test
        void answer_pathOfAHeldSpelling_marksItAndItsVacancies() {
            spelling(PlaceAliasFixture.create().withRaw("Cham").leased("b1", BATCH_ONE.until()));
            Vacancy vacancy = vacancyIn("v1", "Cham");

            List<SpellingOutcome> outcomes = queue.answer(
                    "b1",
                    List.of(locatedIn(
                            "cham",
                            PlaceStep.country("CH"),
                            PlaceStep.region("CH-ZG", "Zug"),
                            PlaceStep.city("Cham"))));

            String cham = places.findAll().stream()
                    .filter(place -> place.name().equals("Cham"))
                    .findFirst()
                    .orElseThrow()
                    .id();
            assertThat(outcomes).singleElement().isInstanceOf(SpellingOutcome.Marked.class);
            assertThat(places.getAlias("cham").state()).isEqualTo(new AliasState.Resolved(List.of(cham)));
            VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces(cham);
        }

        @Test
        void answer_remote_marksItRemote() {
            spelling(PlaceAliasFixture.create().withRaw("Remote").leased("b1", BATCH_ONE.until()));

            queue.answer("b1", List.of(new SpellingAnswer("remote", new PlaceAnswer.Remote())));

            assertThat(places.getAlias("remote").state()).isEqualTo(new AliasState.Remote());
        }

        @Test
        void answer_spellingOfAnotherBatch_isNotHeldAndKeepsWaiting() {
            spelling(PlaceAliasFixture.create().withRaw("Zug").leased("b2", BATCH_ONE.until()));

            List<SpellingOutcome> outcomes =
                    queue.answer("b1", List.of(new SpellingAnswer("zug", new PlaceAnswer.Unsure())));

            assertThat(outcomes).containsExactly(new SpellingOutcome.NotHeld("zug"));
            assertThat(places.getAlias("zug").state())
                    .isEqualTo(new AliasState.Pending(new SpellingLease("b2", BATCH_ONE.until())));
        }

        @Test
        void answer_spellingTheUserPlacedMeanwhile_keepsTheMarkOfTheUser() {
            PlaceAlias held =
                    spelling(PlaceAliasFixture.create().waitingByUser().leased("b1", BATCH_ONE.until()));
            places.updateAlias(held.marked(new AliasState.Remote(), Actor.USER, NOW));

            List<SpellingOutcome> outcomes =
                    queue.answer("b1", List.of(new SpellingAnswer("zug", new PlaceAnswer.Unsure())));

            assertThat(outcomes).containsExactly(new SpellingOutcome.NotHeld("zug"));
            assertThat(places.getAlias("zug"))
                    .extracting(PlaceAlias::state, PlaceAlias::by)
                    .containsExactly(new AliasState.Remote(), Actor.USER);
        }

        @Test
        void answer_userDecidedMeanwhileItGetsNoPlace_keepsTheirDecision() {
            PlaceAlias held = spelling(PlaceAliasFixture.create().withRaw("Mon").leased("b1", BATCH_ONE.until()));
            places.updateAlias(held.marked(new AliasState.NoPlace(), Actor.USER, NOW));
            Vacancy vacancy = vacancyIn("v1", "Mon");

            List<SpellingOutcome> outcomes = queue.answer("b1", List.of(locatedIn("mon", PlaceStep.country("CH"))));

            assertThat(outcomes).containsExactly(new SpellingOutcome.NotHeld("mon"));
            assertThat(places.getAlias("mon").state()).isEqualTo(new AliasState.NoPlace());
            VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces();
        }

        @Test
        void answer_leaseRanOut_isNotHeld() {
            spelling(PlaceAliasFixture.create().withRaw("Zug").leased("b1", BATCH_ONE.until()));
            clock.advance(LEASE);

            List<SpellingOutcome> outcomes =
                    queue.answer("b1", List.of(new SpellingAnswer("zug", new PlaceAnswer.Unsure())));

            assertThat(outcomes).containsExactly(new SpellingOutcome.NotHeld("zug"));
        }

        @Test
        void answer_wrongPath_isRefusedWithTheReason() {
            spelling(PlaceAliasFixture.create().withRaw("Zug").leased("b1", BATCH_ONE.until()));

            List<SpellingOutcome> outcomes = queue.answer("b1", List.of(locatedIn("zug", PlaceStep.country("XX"))));

            assertThat(outcomes)
                    .containsExactly(new SpellingOutcome.Refused("zug", "Not an ISO 3166 country code: XX"));
            assertThat(places.getAlias("zug").state()).isInstanceOf(AliasState.Pending.class);
        }

        @Test
        void answer_sameSpellingTwice_takesTheFirst() {
            spelling(PlaceAliasFixture.create().withRaw("Zug").leased("b1", BATCH_ONE.until()));

            List<SpellingOutcome> outcomes = queue.answer(
                    "b1",
                    List.of(
                            new SpellingAnswer("zug", new PlaceAnswer.Unsure()),
                            new SpellingAnswer("zug", new PlaceAnswer.Remote())));

            assertThat(outcomes)
                    .extracting(outcome -> outcome.getClass().getSimpleName())
                    .containsExactly("Marked", "Refused");
            assertThat(places.getAlias("zug").state()).isEqualTo(new AliasState.Unsure());
        }
    }

    @Nested
    class CountryAnswered {

        private static final String BALZERS_NAMES_MORE = """
                "Balzers" names more than a country, so the country CH alone is not its place. Answer the place \
                itself, as a path from its own country down: [{kind: country, code}, {kind: region, code, name}, \
                {kind: city, name}]. Its country may be another than CH. Words about remote work or several places beside a \
                country do not stand in its way. If you are not sure where it is, answer \
                unsure: true.""";

        private void held(String raw) {
            spelling(PlaceAliasFixture.create().withRaw(raw).leased("b1", BATCH_ONE.until()));
        }

        @Test
        void answer_countryPathForACity_isRefusedWithTheReason() {
            held("Balzers");

            List<SpellingOutcome> outcomes = queue.answer("b1", List.of(locatedIn("balzers", PlaceStep.country("CH"))));

            assertThat(outcomes).containsExactly(new SpellingOutcome.Refused("balzers", BALZERS_NAMES_MORE));
        }

        @ParameterizedTest
        @ValueSource(strings = {"ch", " CH "})
        void answer_countryCodeWrittenOtherwise_isRefusedToo(String code) {
            held("Balzers");

            List<SpellingOutcome> outcomes = queue.answer("b1", List.of(locatedIn("balzers", PlaceStep.country(code))));

            assertThat(outcomes).containsExactly(new SpellingOutcome.Refused("balzers", BALZERS_NAMES_MORE));
        }

        @Test
        void answer_countryIdForACity_isRefusedWithTheReason() {
            Place switzerland = stored(PlaceFixture.country());
            held("Balzers");

            List<SpellingOutcome> outcomes =
                    queue.answer("b1", List.of(locatedIn("balzers", PlaceStep.known(switzerland.id()))));

            assertThat(outcomes).containsExactly(new SpellingOutcome.Refused("balzers", BALZERS_NAMES_MORE));
        }

        @Test
        void answer_countryForACity_storesNothing() {
            held("Balzers");
            Vacancy vacancy = vacancyIn("v1", "Balzers");

            queue.answer("b1", List.of(locatedIn("balzers", PlaceStep.country("CH"))));

            assertThat(places.findAll()).isEmpty();
            assertThat(places.getAlias("balzers").state()).isEqualTo(new AliasState.Pending(BATCH_ONE));
            VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces();
        }

        @Test
        void answer_theCountryNamed_marksItWithTheCountry() {
            Place switzerland = stored(PlaceFixture.country());
            held("Schweiz");

            queue.answer("b1", List.of(locatedIn("schweiz", PlaceStep.country("CH"))));

            assertThat(places.getAlias("schweiz").state())
                    .isEqualTo(new AliasState.Resolved(List.of(switzerland.id())));
        }

        @Test
        void answer_anotherCountry_isRefusedNamingIt() {
            held("Schweiz");

            List<SpellingOutcome> outcomes = queue.answer("b1", List.of(locatedIn("schweiz", PlaceStep.country("DE"))));

            assertThat(outcomes).containsExactly(new SpellingOutcome.Refused("schweiz", """
                    "Schweiz" does not name the country DE. Answer the country it names, [{kind: country, code}], or \
                    unsure: true."""));
        }

        @Test
        void answer_regionNamedLikeACountry_isRefused() {
            held("Georgia, USA");

            List<SpellingOutcome> outcomes =
                    queue.answer("b1", List.of(locatedIn("georgia usa", PlaceStep.country("US"))));

            assertThat(outcomes).containsExactly(new SpellingOutcome.Refused("georgia usa", """
                    "Georgia, USA" names more than the country US. When it names several countries, answer one path \
                    for each; when one of the names is a region or a town, answer that place, as a path from its own \
                    country down. If you are not sure, answer unsure: true."""));
        }

        @Test
        void answer_citiesAndTheCountryNamed_marksItWithAll() {
            held("Zürich, Genf, Deutschland");

            queue.answer(
                    "b1",
                    List.of(new SpellingAnswer(
                            "zurich genf deutschland",
                            new PlaceAnswer.Located(List.of(
                                    List.of(
                                            PlaceStep.country("CH"),
                                            PlaceStep.region("CH-ZH", "Zürich"),
                                            PlaceStep.city("Zürich")),
                                    List.of(
                                            PlaceStep.country("CH"),
                                            PlaceStep.region("CH-GE", "Genf"),
                                            PlaceStep.city("Genf")),
                                    List.of(PlaceStep.country("DE")))))));

            assertThat(places.getAlias("zurich genf deutschland").state().placeIds())
                    .hasSize(3);
        }
    }

    @Test
    void waitingForAgent_heldOrNot_countsSpellingsOfComparedVacancies() {
        waiting("Zug");
        spelling(PlaceAliasFixture.create().withRaw("Bern").leased("b1", BATCH_ONE.until()));
        waiting("Chur");
        vacancyIn("v1", "Zug");
        vacancyIn("v2", "Bern");
        store(
                vacancies,
                VacancyFixture.create().withIdAndSource("v3").withCity("Chur").titleRejected("junior"));

        long waiting = queue.waitingForAgent();

        assertThat(waiting).isEqualTo(2);
    }
}
