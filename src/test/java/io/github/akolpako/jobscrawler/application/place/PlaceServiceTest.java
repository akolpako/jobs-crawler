package io.github.akolpako.jobscrawler.application.place;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeTownRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingPlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceEdit;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceEntry;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingEntry;
import io.github.akolpako.jobscrawler.application.port.in.place.UnknownPlaceException;
import io.github.akolpako.jobscrawler.application.port.in.place.UnknownSpellingException;
import io.github.akolpako.jobscrawler.application.port.out.place.DuplicatePlaceException;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.config.SearchQuery;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.SourceLocation;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.place.PlaceHolds;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.place.Town;
import io.github.akolpako.jobscrawler.domain.place.TownFile;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class PlaceServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-23T08:00:00Z");
    private static final PlaceStep SWITZERLAND = PlaceStep.country("CH");
    private static final PlaceStep SPAIN = PlaceStep.country("ES");
    private static final PlaceStep ZUG_REGION = PlaceStep.region("CH-ZG", "Zug");

    private final FakePlaceRepository places = new FakePlaceRepository();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeSourceConfigRepository sources = new FakeSourceConfigRepository();
    private final FakeTownRepository towns = new FakeTownRepository();
    private final MutableClock clock = new MutableClock(NOW);
    private final PlaceService service = serviceOver(places);

    private PlaceService serviceOver(PlaceRepository stored) {
        return new PlaceService(
                new PlaceStores(stored, vacancies, sources),
                towns.downloads(userCountries(stored), clock),
                new SourceNames(Map.of("jobsch", "jobs.ch")),
                clock);
    }

    private UserCountries userCountries(PlaceRepository stored) {
        return new UserCountries(stored, sources, new SourceCountries(Map.of("jobsch", Set.of("CH"))));
    }

    private void sourceSearching(SourceLocation... locations) {
        sources.save(SourceConfigFixture.create()
                .withKeywords("java")
                .withLocations(locations)
                .build());
    }

    private SourceConfig source() {
        return sources.findById("jobsch").orElseThrow();
    }

    private Place stored(PlaceFixture fixture) {
        return places.insert(fixture.unsaved().build());
    }

    private PlaceAlias spelling(PlaceAliasFixture fixture) {
        return places.insertAlias(fixture.unsaved().build());
    }

    private Vacancy vacancyIn(String id, String city) {
        return store(vacancies, VacancyFixture.create().withIdAndSource(id).withCity(city));
    }

    private Vacancy vacancyIn(String id, String city, String... placeIds) {
        return store(
                vacancies,
                VacancyFixture.create().withIdAndSource(id).withCity(city).withPlaceIds(placeIds));
    }

    private static PlaceAnswer located(PlaceStep... path) {
        return new PlaceAnswer.Located(List.of(List.of(path)));
    }

    private PlaceAlias resolve(String key, List<PlaceStep>... paths) {
        return service.resolve(key, new PlaceAnswer.Located(List.of(paths)), Actor.AGENT);
    }

    private Place placeNamed(String name) {
        return places.findAll().stream()
                .filter(place -> place.name().equals(name))
                .findFirst()
                .orElseThrow();
    }

    private Place city(String name) {
        return places.findAll().stream()
                .filter(place -> place.kind() == PlaceKind.CITY && place.name().equals(name))
                .findFirst()
                .orElseThrow();
    }

    private Place switzerland() {
        return stored(PlaceFixture.country());
    }

    private Place zugRegionIn(Place country) {
        return stored(PlaceFixture.region().withParentId(country.id()));
    }

    private Place cityIn(Place parent, String name) {
        return stored(PlaceFixture.city().withParentId(parent.id()).withName(name));
    }

    @Nested
    class Resolve {

        @Test
        void pathFromCountry_makesTheMissingPlaces() {
            spelling(PlaceAliasFixture.create().withRaw("Cham"));

            resolve("cham", List.of(SWITZERLAND, ZUG_REGION, PlaceStep.city("Cham")));

            assertThat(places.findAll())
                    .extracting(Place::kind, Place::name, Place::code, Place::by)
                    .containsExactly(
                            tuple(PlaceKind.COUNTRY, "Switzerland", "CH", Actor.AGENT),
                            tuple(PlaceKind.REGION, "Zug", "CH-ZG", Actor.AGENT),
                            tuple(PlaceKind.CITY, "Cham", null, Actor.AGENT),
                            tuple(PlaceKind.CITY, "Zug", null, Actor.AGENT));
        }

        @Test
        void pathFromCountry_givesTheSpellingAndItsVacanciesThePlace() {
            spelling(PlaceAliasFixture.create().withRaw("Cham"));
            Vacancy vacancy = vacancyIn("v1", "6330 Cham");

            PlaceAlias marked = resolve("cham", List.of(SWITZERLAND, ZUG_REGION, PlaceStep.city("Cham")));

            String cham = placeNamed("Cham").id();
            assertThat(marked.state()).isEqualTo(new AliasState.Resolved(List.of(cham)));
            VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces(cham);
        }

        @Test
        void storedPlaces_areNotMadeAgain() {
            Place country = switzerland();
            Place region = zugRegionIn(country);
            Place cham = cityIn(region, "Cham");
            spelling(PlaceAliasFixture.create().withRaw("Cham ZG"));

            resolve("cham zg", List.of(SWITZERLAND, ZUG_REGION, PlaceStep.city("CHAM")));

            assertThat(places.findAll()).containsExactly(country, region, cham);
        }

        @Test
        void regionOfAStoredCodeUnderAnotherName_isNotMadeAgain() {
            Place region = zugRegionIn(switzerland());
            spelling(PlaceAliasFixture.create().withRaw("Baar"));

            resolve("baar", List.of(SWITZERLAND, PlaceStep.region("CH-ZG", "Kanton Zug"), PlaceStep.city("Baar")));

            assertThat(placeNamed("Baar").parentId()).isEqualTo(region.id());
            assertThat(places.findAll()).extracting(Place::name).containsExactly("Switzerland", "Zug", "Baar");
        }

        @Test
        void pathToRegionHoldingCityOfItsName_givesTheCity() {
            Place zug = cityIn(zugRegionIn(switzerland()), "Zug");
            spelling(PlaceAliasFixture.create().withRaw("Kanton Zug"));

            PlaceAlias marked = resolve("kanton zug", List.of(SWITZERLAND, ZUG_REGION));

            assertThat(marked.state().placeIds()).containsExactly(zug.id());
        }

        @Test
        void pathToRegionWithoutCityOfItsName_givesTheRegion() {
            switzerland();
            spelling(PlaceAliasFixture.create().withRaw("Vaud"));

            PlaceAlias marked = resolve("vaud", List.of(SWITZERLAND, PlaceStep.region("CH-VD", "Vaud")));

            assertThat(marked.state().placeIds())
                    .containsExactly(placeNamed("Vaud").id());
        }

        @Test
        void knownPlaceById_givesIt() {
            Place cham = cityIn(zugRegionIn(switzerland()), "Cham");
            spelling(PlaceAliasFixture.create().withRaw("Cham"));

            PlaceAlias marked = resolve("cham", List.of(PlaceStep.known(cham.id())));

            assertThat(marked.state().placeIds()).containsExactly(cham.id());
        }

        @Test
        void pathFromKnownPlace_makesTheRestUnderIt() {
            Place region = zugRegionIn(switzerland());
            spelling(PlaceAliasFixture.create().withRaw("Risch"));

            resolve("risch", List.of(PlaceStep.known(region.id()), PlaceStep.city("Risch")));

            assertThat(placeNamed("Risch").parentId()).isEqualTo(region.id());
        }

        @Test
        void severalPaths_giveSeveralPlaces() {
            Place country = switzerland();
            Place bern = cityIn(country, "Bern");
            Place luzern = cityIn(country, "Luzern");
            spelling(PlaceAliasFixture.create().withRaw("Bern, Luzern"));

            PlaceAlias marked =
                    resolve("bern luzern", List.of(PlaceStep.known(bern.id())), List.of(PlaceStep.known(luzern.id())));

            assertThat(marked.state().placeIds()).containsExactly(bern.id(), luzern.id());
        }

        @Test
        void newPlaceLikeAStoredOne_isMadeMarkedPossiblyTheSame() {
            Place cham = cityIn(zugRegionIn(switzerland()), "Cham");
            spelling(PlaceAliasFixture.create().withRaw("Chamm"));

            PlaceAlias marked = resolve("chamm", List.of(SWITZERLAND, PlaceStep.city("Cham")));

            assertThat(places.get(marked.state().placeIds().getFirst()))
                    .extracting(Place::parentId, Place::possibleDuplicateOf)
                    .containsExactly(placeNamed("Switzerland").id(), cham.id());
        }

        @Test
        void newCityInRegionOfItsName_takesOverTheSpellingsOfTheRegion() {
            Place region = zugRegionIn(switzerland());
            spelling(PlaceAliasFixture.create().withRaw("Kanton Zug").resolved(region.id()));
            Vacancy vacancy = vacancyIn("v1", "Kanton Zug", region.id());
            spelling(PlaceAliasFixture.create().withRaw("Zug"));

            resolve("zug", List.of(SWITZERLAND, ZUG_REGION, PlaceStep.city("Zug")));

            String zug = city("Zug").id();
            assertThat(places.getAlias("kanton zug").state().placeIds()).containsExactly(zug);
            VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces(zug);
        }

        @Test
        void placeMadeByAnotherInstanceMeanwhile_isTaken() {
            spelling(PlaceAliasFixture.create().withRaw("Cham"));
            PlaceService raced = serviceOver(new AnotherInstanceMakesItFirst(places));

            PlaceAlias marked =
                    raced.resolve("cham", new PlaceAnswer.Located(List.of(List.of(SWITZERLAND))), Actor.AGENT);

            assertThat(places.findAll())
                    .singleElement()
                    .extracting(Place::id)
                    .isEqualTo(marked.state().placeIds().getFirst());
        }

        @Test
        void remote_takesThePlacesOffItsVacancies() {
            Place bern = cityIn(switzerland(), "Bern");
            spelling(PlaceAliasFixture.create().withRaw("Home office").resolved(bern.id()));
            Vacancy vacancy = vacancyIn("v1", "Home office", bern.id());

            PlaceAlias marked = service.resolve("home office", new PlaceAnswer.Remote(), Actor.AGENT);

            assertThat(marked.state()).isEqualTo(new AliasState.Remote());
            VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces();
        }

        @Test
        void noPlace_takesThePlacesOffItsVacanciesAndKeepsTheirCity() {
            Place bern = cityIn(switzerland(), "Bern");
            spelling(PlaceAliasFixture.create().withRaw("Opportunity").resolved(bern.id()));
            Vacancy vacancy = vacancyIn("v1", "Opportunity", bern.id());

            PlaceAlias marked = service.resolve("opportunity", new PlaceAnswer.NoPlace(), Actor.USER);

            assertThat(marked)
                    .extracting(PlaceAlias::state, PlaceAlias::by)
                    .containsExactly(new AliasState.NoPlace(), Actor.USER);
            VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces();
            assertThat(vacancies.get(vacancy).city()).isEqualTo("Opportunity");
        }

        @Test
        void placeAfterNoPlace_isGivenToTheVacancies() {
            Place bern = cityIn(switzerland(), "Bern");
            spelling(PlaceAliasFixture.create().withRaw("Opportunity").noPlace());
            Vacancy vacancy = vacancyIn("v1", "Opportunity");

            resolve("opportunity", List.of(PlaceStep.known(bern.id())));

            VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces(bern.id());
        }

        @Test
        void remoteAfterNoPlace_marksItRemote() {
            spelling(PlaceAliasFixture.create().withRaw("Opportunity").noPlace());

            PlaceAlias marked = service.resolve("opportunity", new PlaceAnswer.Remote(), Actor.USER);

            assertThat(marked.state()).isEqualTo(new AliasState.Remote());
        }

        @Test
        void unknownSpelling_isRefused() {
            assertThatThrownBy(() -> resolve("cham", List.of(SWITZERLAND)))
                    .isInstanceOf(UnknownSpellingException.class);
        }

        @Test
        void unknownPlaceId_isRefused() {
            spelling(PlaceAliasFixture.create().withRaw("Cham"));

            assertThatThrownBy(() -> resolve("cham", List.of(PlaceStep.known("place-unknown"))))
                    .isInstanceOf(InvalidValueException.class);
        }

        @Test
        void countryCodeNotIso_isRefused() {
            spelling(PlaceAliasFixture.create().withRaw("Cham"));

            assertThatThrownBy(() -> resolve("cham", List.of(PlaceStep.country("XX"), PlaceStep.city("Cham"))))
                    .isInstanceOf(InvalidValueException.class);
        }

        @Test
        void pathStartingBelowCountry_isRefused() {
            spelling(PlaceAliasFixture.create().withRaw("Cham"));

            assertThatThrownBy(() -> resolve("cham", List.of(PlaceStep.city("Cham"))))
                    .isInstanceOf(InvalidValueException.class);
        }

        @Test
        void regionOfAnotherCountry_isRefused() {
            zugRegionIn(switzerland());
            spelling(PlaceAliasFixture.create().withRaw("Cham"));

            assertThatThrownBy(() -> resolve("cham", List.of(PlaceStep.country("DE"), ZUG_REGION)))
                    .isInstanceOf(InvalidValueException.class);
        }
    }

    @Nested
    class Create {

        @Test
        void pathFromKnownRegion_makesTheCityAsTheUser() {
            Place region = zugRegionIn(switzerland());

            Place created = service.create(List.of(PlaceStep.known(region.id()), PlaceStep.city("Cham")), Actor.USER);

            assertThat(places.findById(created.id())).contains(created);
            assertThat(created)
                    .extracting(Place::kind, Place::name, Place::parentId, Place::by)
                    .containsExactly(PlaceKind.CITY, "Cham", region.id(), Actor.USER);
        }

        @Test
        void pathFromCountry_makesTheMissingPlacesAbove() {
            service.create(List.of(SWITZERLAND, ZUG_REGION, PlaceStep.city("Cham")), Actor.USER);

            assertThat(places.findAll())
                    .extracting(Place::kind, Place::name, Place::code)
                    .containsExactly(
                            tuple(PlaceKind.COUNTRY, "Switzerland", "CH"),
                            tuple(PlaceKind.REGION, "Zug", "CH-ZG"),
                            tuple(PlaceKind.CITY, "Cham", null),
                            tuple(PlaceKind.CITY, "Zug", null));
        }

        @Test
        void storedPlace_isAnsweredNotMadeAgain() {
            Place region = zugRegionIn(switzerland());
            Place cham = cityIn(region, "Cham");

            Place created = service.create(List.of(PlaceStep.known(region.id()), PlaceStep.city("cham")), Actor.USER);

            assertThat(created).isEqualTo(cham);
            assertThat(places.findAll()).hasSize(3);
        }

        @Test
        void cityNamedLikeAStoredOneInItsCountry_isMarkedAsPossiblyTheSame() {
            Place country = switzerland();
            Place cham = cityIn(zugRegionIn(country), "Cham");

            Place created = service.create(List.of(PlaceStep.known(country.id()), PlaceStep.city("Cham")), Actor.USER);

            assertThat(created.possibleDuplicateOf()).isEqualTo(cham.id());
        }

        @Test
        void pathEndingInRegionWithACityOfItsName_answersThatCity() {
            Place region = zugRegionIn(switzerland());
            Place zug = cityIn(region, "Zug");

            Place created = service.create(List.of(SWITZERLAND, ZUG_REGION), Actor.USER);

            assertThat(created).isEqualTo(zug);
        }

        @Test
        void emptyPath_isRefused() {
            assertThatThrownBy(() -> service.create(List.of(), Actor.USER))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("A place is given by a path of at least one step");
        }

        @Test
        void regionWithoutIsoCode_isRefused() {
            assertThatThrownBy(() -> service.create(List.of(SWITZERLAND, PlaceStep.region("AG", "Aargau")), Actor.USER))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("No region of ISO 3166-2 has the code AG: a region is one of the first level of its "
                            + "country, such as CH-ZG");
        }
    }

    @Nested
    class Edit {

        @Test
        void rename_keepsIdAndVacancies() {
            Place cham = cityIn(zugRegionIn(switzerland()), "Chamm");
            Vacancy vacancy = vacancyIn("v1", "Cham", cham.id());

            Place renamed = service.edit(cham.id(), new PlaceEdit("Cham", null, false), 0L);

            assertThat(renamed).extracting(Place::id, Place::name).containsExactly(cham.id(), "Cham");
            VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces(cham.id());
        }

        @Test
        void rename_keepsTheQueryOfALinkedSourceLocation() {
            Place cham = cityIn(zugRegionIn(switzerland()), "Chamm");
            sourceSearching(new SourceLocation("Chamm", cham.id()));

            service.edit(cham.id(), new PlaceEdit("Cham", null, false), 0L);

            assertThat(source().searches()).containsExactly(new SearchQuery("java", "Chamm"));
            assertThat(source().locations()).containsExactly(new SourceLocation("Chamm", cham.id()));
        }

        @Test
        void move_putsItUnderTheNewParent() {
            Place country = switzerland();
            Place cham = cityIn(country, "Cham");
            Place region = zugRegionIn(country);

            Place moved = service.edit(cham.id(), new PlaceEdit(null, region.id(), false), 0L);

            assertThat(moved.parentId()).isEqualTo(region.id());
        }

        @Test
        void distinct_takesTheMarkOff() {
            Place country = switzerland();
            Place cham = stored(PlaceFixture.city()
                    .withParentId(country.id())
                    .withName("Cham")
                    .withPossibleDuplicateOf("place-cham-zg"));

            Place edited = service.edit(cham.id(), new PlaceEdit(null, null, true), 0L);

            assertThat(edited.possibleDuplicateOf()).isNull();
        }

        @Test
        void staleVersion_isRefused() {
            Place cham = cityIn(switzerland(), "Cham");
            service.edit(cham.id(), new PlaceEdit("Cham ZG", null, false), 0L);

            assertThatThrownBy(() -> service.edit(cham.id(), new PlaceEdit("Cham", null, false), 0L))
                    .isInstanceOf(ConcurrentUpdateException.class);
        }

        @Test
        void cityRenamedLikeItsRegion_takesOverTheSpellingsOfTheRegion() {
            Place region = zugRegionIn(switzerland());
            Place city = cityIn(region, "Zugg");
            spelling(PlaceAliasFixture.create().withRaw("Kanton Zug").resolved(region.id()));
            Vacancy vacancy = vacancyIn("v1", "Kanton Zug", region.id());

            service.edit(city.id(), new PlaceEdit("Zug", null, false), 0L);

            VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces(city.id());
        }

        @Test
        void cityNamedLikeItsRegion_isRenamedWithIt() {
            Place region = zugRegionIn(switzerland());
            Place zug = cityIn(region, "Zug");

            service.edit(zug.id(), new PlaceEdit("Zoug", null, false), 0L);

            assertThat(places.findAll()).extracting(Place::name).containsExactly("Switzerland", "Zoug", "Zoug");
        }

        @Test
        void cityNamedLikeItsRegion_nameTakenByAnotherRegion_renamesNeither() {
            Place country = switzerland();
            Place region = zugRegionIn(country);
            Place zug = cityIn(region, "Zug");
            stored(PlaceFixture.region()
                    .withId("place-ch-lu")
                    .withParentId(country.id())
                    .withName("Luzern")
                    .withCode("CH-LU"));

            assertThatThrownBy(() -> service.edit(zug.id(), new PlaceEdit("Luzern", null, false), 0L))
                    .isInstanceOf(DuplicatePlaceException.class);
            assertThat(places.findAll()).extracting(Place::name).containsExactly("Switzerland", "Luzern", "Zug", "Zug");
        }

        @Test
        void country_isRefused() {
            Place country = switzerland();

            assertThatThrownBy(() -> service.edit(country.id(), new PlaceEdit("Schweiz", null, false), 0L))
                    .isInstanceOf(InvalidValueException.class);
        }

        @Test
        void unknownPlace_isRefused() {
            assertThatThrownBy(() -> service.edit("place-unknown", new PlaceEdit("Cham", null, false), 0L))
                    .isInstanceOf(UnknownPlaceException.class);
        }
    }

    @Nested
    class Merge {

        private Place country;
        private Place genf;
        private Place geneve;

        @BeforeEach
        void twoNamesOfGeneva() {
            country = switzerland();
            geneve = cityIn(country, "Genève");
            genf = stored(PlaceFixture.city()
                    .withParentId(country.id())
                    .withName("Genf")
                    .withPossibleDuplicateOf(geneve.id()));
        }

        @Test
        void spellingsAndVacancies_moveToTheKeptPlace() {
            spelling(PlaceAliasFixture.create().withRaw("Genf").resolved(genf.id()));
            Vacancy vacancy = vacancyIn("v1", "Genf", genf.id());

            service.merge(geneve.id(), genf.id());

            assertThat(places.getAlias("genf").state().placeIds()).containsExactly(geneve.id());
            VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces(geneve.id());
        }

        @Test
        void sourceLocations_moveToTheKeptPlaceWithTheirQuery() {
            sourceSearching(new SourceLocation("Genf", genf.id()), SourceLocation.of("Bern"));

            service.merge(geneve.id(), genf.id());

            assertThat(source().locations())
                    .containsExactly(new SourceLocation("Genf", geneve.id()), SourceLocation.of("Bern"));
            assertThat(source().searches())
                    .containsExactly(new SearchQuery("java", "Genf"), new SearchQuery("java", "Bern"));
        }

        @Test
        void sourceWithoutLocationsOfTheMergedPlace_isNotWritten() {
            sourceSearching(new SourceLocation("Genève", geneve.id()));

            service.merge(geneve.id(), genf.id());

            assertThat(source().version()).isZero();
        }

        @Test
        void placesInside_moveToTheKeptPlace() {
            Place district =
                    stored(PlaceFixture.district().withParentId(genf.id()).withName("Carouge"));

            service.merge(geneve.id(), genf.id());

            assertThat(places.get(district.id()).parentId()).isEqualTo(geneve.id());
        }

        @Test
        void mergedPlace_isRemoved() {
            service.merge(geneve.id(), genf.id());

            assertThat(places.findById(genf.id())).isEmpty();
        }

        @Test
        void placeLikeTheMergedOne_isNowLikeTheKeptOne() {
            Place other = stored(PlaceFixture.city()
                    .withParentId(country.id())
                    .withName("Genff")
                    .withPossibleDuplicateOf(genf.id()));

            service.merge(geneve.id(), genf.id());

            assertThat(places.get(other.id()).possibleDuplicateOf()).isEqualTo(geneve.id());
        }

        @Test
        void keptPlaceMarkedLikeTheMergedOne_losesTheMark() {
            Place kept = service.merge(genf.id(), geneve.id());

            assertThat(kept.possibleDuplicateOf()).isNull();
        }

        @Test
        void placeOfOneNameInBoth_isMergedIntoTheKeptOne() {
            Place mergedCarouge =
                    stored(PlaceFixture.district().withParentId(genf.id()).withName("Carouge"));
            Place keptCarouge =
                    stored(PlaceFixture.district().withParentId(geneve.id()).withName("Carouge"));
            spelling(PlaceAliasFixture.create().withRaw("Carouge GE").resolved(mergedCarouge.id()));
            Vacancy vacancy = vacancyIn("v1", "Carouge GE", mergedCarouge.id());

            service.merge(geneve.id(), genf.id());

            assertThat(places.findById(mergedCarouge.id())).isEmpty();
            assertThat(places.getAlias("carouge ge").state().placeIds()).containsExactly(keptCarouge.id());
            VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces(keptCarouge.id());
        }

        @Test
        void sourceLocationOfAPlaceOfOneNameInBoth_movesToTheKeptOne() {
            Place mergedCarouge =
                    stored(PlaceFixture.district().withParentId(genf.id()).withName("Carouge"));
            Place keptCarouge =
                    stored(PlaceFixture.district().withParentId(geneve.id()).withName("Carouge"));
            sourceSearching(new SourceLocation("Carouge GE", mergedCarouge.id()));

            service.merge(geneve.id(), genf.id());

            assertThat(source().locations()).containsExactly(new SourceLocation("Carouge GE", keptCarouge.id()));
        }

        @Test
        void placesOfOneNameInBoth_areMergedDownTheTree() {
            Place keptRegion = stored(PlaceFixture.region()
                    .withParentId(country.id())
                    .withName("Genève")
                    .withCode("CH-GE"));
            Place mergedRegion = stored(PlaceFixture.region()
                    .withParentId(country.id())
                    .withName("Genf")
                    .withCode("CH-GF"));
            Place keptCity = cityIn(keptRegion, "Genève");
            Place mergedCity = cityIn(mergedRegion, "Geneve");
            Place keptDistrict =
                    stored(PlaceFixture.district().withParentId(keptCity.id()).withName("Carouge"));
            Place mergedDistrict =
                    stored(PlaceFixture.district().withParentId(mergedCity.id()).withName("Carouge"));
            Place onlyMerged =
                    stored(PlaceFixture.district().withParentId(mergedCity.id()).withName("Plainpalais"));
            spelling(PlaceAliasFixture.create().withRaw("Carouge").resolved(mergedDistrict.id()));

            service.merge(keptRegion.id(), mergedRegion.id());

            assertThat(places.findAll())
                    .extracting(Place::id)
                    .doesNotContain(mergedRegion.id(), mergedCity.id(), mergedDistrict.id());
            assertThat(places.get(onlyMerged.id()).parentId()).isEqualTo(keptCity.id());
            assertThat(places.getAlias("carouge").state().placeIds()).containsExactly(keptDistrict.id());
        }

        @Test
        void placesOfDifferentKinds_areRefused() {
            Place region = zugRegionIn(country);

            assertThatThrownBy(() -> service.merge(region.id(), genf.id())).isInstanceOf(InvalidValueException.class);
        }

        @Test
        void intoItself_isRefused() {
            assertThatThrownBy(() -> service.merge(genf.id(), genf.id())).isInstanceOf(InvalidValueException.class);
        }

        @Test
        void countries_areRefused() {
            Place germany = stored(PlaceFixture.country().withName("Germany").withCode("DE"));

            assertThatThrownBy(() -> service.merge(country.id(), germany.id()))
                    .isInstanceOf(InvalidValueException.class);
        }
    }

    @Test
    void resolve_userGivesACityItsCountry_isTaken() {
        Place country = switzerland();
        spelling(PlaceAliasFixture.create().withRaw("Deutschschweiz"));

        PlaceAlias marked = service.resolve(
                "deutschschweiz", new PlaceAnswer.Located(List.of(List.of(PlaceStep.known(country.id())))), Actor.USER);

        assertThat(marked.state()).isEqualTo(new AliasState.Resolved(List.of(country.id())));
    }

    @Test
    void unmark_resolvedSpelling_waitsAgainAndItsVacanciesLoseThePlace() {
        Place bern = cityIn(switzerland(), "Bern");
        spelling(PlaceAliasFixture.create().withRaw("Bern").resolved(bern.id()));
        Vacancy vacancy = vacancyIn("v1", "Bern", bern.id());

        PlaceAlias unmarked = service.unmark("bern");

        assertThat(unmarked)
                .extracting(PlaceAlias::state, PlaceAlias::by)
                .containsExactly(new AliasState.Pending(), Actor.USER);
        VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces();
    }

    @Test
    void unmark_spellingThatGetsNoPlace_waitsForTheUserAgain() {
        spelling(PlaceAliasFixture.create().withRaw("Opportunity").noPlace());

        PlaceAlias unmarked = service.unmark("opportunity");

        assertThat(unmarked)
                .extracting(PlaceAlias::state, PlaceAlias::by, PlaceAlias::leftToUser)
                .containsExactly(new AliasState.Pending(), Actor.USER, true);
    }

    @Nested
    class WhatTheServerKnows {

        @Test
        void newRegion_takesTheNameOfItsCityAndComesWithIt() {
            switzerland();

            Place created =
                    service.create(List.of(SWITZERLAND, PlaceStep.region("CH-LU", "Kanton Luzern")), Actor.USER);

            assertThat(created).extracting(Place::kind, Place::name).containsExactly(PlaceKind.CITY, "Luzern");
            assertThat(places.findAll())
                    .extracting(Place::kind, Place::name, Place::code)
                    .containsExactly(
                            tuple(PlaceKind.COUNTRY, "Switzerland", "CH"),
                            tuple(PlaceKind.REGION, "Luzern", "CH-LU"),
                            tuple(PlaceKind.CITY, "Luzern", null));
        }

        @Test
        void newRegionWithoutACityOfItsName_takesItsEnglishName() {
            switzerland();

            Place created = service.create(List.of(SWITZERLAND, PlaceStep.region("CH-VD", "Waadt")), Actor.USER);

            assertThat(created.name()).isEqualTo("Vaud");
        }

        @Test
        void storedCity_isFoundByAnotherOfItsNames() {
            Place country = switzerland();
            Place region = stored(PlaceFixture.region()
                    .withParentId(country.id())
                    .withName("Geneva")
                    .withCode("CH-GE"));
            Place geneva = cityIn(region, "Geneva");
            spelling(PlaceAliasFixture.create().withRaw("Genève"));

            PlaceAlias marked = resolve(
                    "geneve", List.of(SWITZERLAND, PlaceStep.region("CH-GE", "Genève"), PlaceStep.city("Genève")));

            assertThat(marked.state().placeIds()).containsExactly(geneva.id());
            assertThat(places.findAll()).hasSize(3);
        }

        @Test
        void newCity_takesTheNameTheServerKnows() {
            Place country = switzerland();

            Place created = service.create(List.of(PlaceStep.known(country.id()), PlaceStep.city("Genf")), Actor.USER);

            assertThat(created.name()).isEqualTo("Geneva");
        }

        @Test
        void cityTheServerDoesNotKnow_keepsItsName() {
            Place country = switzerland();

            Place created =
                    service.create(List.of(PlaceStep.known(country.id()), PlaceStep.city("Suurstoffi")), Actor.USER);

            assertThat(created.name()).isEqualTo("Suurstoffi");
        }

        @Test
        void regionTheServerDoesNotKnow_isRefusedBeforeAnythingIsStored() {
            spelling(PlaceAliasFixture.create().withRaw("Cham"));

            assertThatThrownBy(() -> resolve(
                            "cham", List.of(SWITZERLAND, PlaceStep.region("CH-XX", "Nowhere"), PlaceStep.city("Cham"))))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageStartingWith("No region of ISO 3166-2 has the code CH-XX");
            assertThat(places.findAll()).isEmpty();
        }

        @Test
        void newCountry_downloadsItsTowns() {
            service.create(List.of(SWITZERLAND), Actor.USER);

            assertThat(towns.findTownsNamed("CH", "magenwil"))
                    .extracting(Town::name, Town::region)
                    .containsExactly(tuple("Mägenwil", "CH-AG"));
        }

        @Test
        void smallTownOfADownloadedCountry_takesItsName() {
            Place country = service.create(List.of(SWITZERLAND), Actor.USER);

            Place created =
                    service.create(List.of(PlaceStep.known(country.id()), PlaceStep.city("Maegenwil")), Actor.USER);

            assertThat(created.name()).isEqualTo("Mägenwil");
        }

        @ParameterizedTest
        @EnumSource(mode = EnumSource.Mode.EXCLUDE, names = "USER")
        void countryAbroadStoredByTheServerOrAnAgent_isNotDownloaded(Actor by) {
            sourceSearching();
            spelling(PlaceAliasFixture.create().withRaw("Getafe"));
            spelling(PlaceAliasFixture.create().withRaw("Madrid"));

            service.resolve("getafe", located(SPAIN, PlaceStep.city("Getafe")), by);
            towns.downloads(userCountries(places), clock).requestMissing();
            service.resolve("madrid", located(SPAIN, PlaceStep.city("Madrid")), by);

            assertThat(places.findAll()).extracting(Place::name).contains("Spain", "Getafe", "Madrid");
            assertThat(towns.findFiles()).isEmpty();
        }

        @ParameterizedTest
        @EnumSource(mode = EnumSource.Mode.EXCLUDE, names = "USER")
        void userCountryStoredByTheServerOrAnAgent_isDownloaded(Actor by) {
            sourceSearching();
            spelling(PlaceAliasFixture.create().withRaw("Cham"));

            service.resolve("cham", located(SWITZERLAND, PlaceStep.city("Cham")), by);

            assertThat(towns.findFile("CH")).isPresent();
        }

        @Test
        void placeAddedByTheUserInACountryAbroadStoredAlready_downloadsItsTowns() {
            Place country = stored(PlaceFixture.country().withCode("ES").withName("Spain"));

            service.create(List.of(PlaceStep.known(country.id()), PlaceStep.city("Getafe")), Actor.USER);

            assertThat(towns.findFile("ES")).isPresent();
        }

        @Test
        void countryWhoseTownsCannotBeHad_isStoredWithTheFailure() {
            service.create(List.of(PlaceStep.country("DE")), Actor.USER);

            assertThat(towns.findFile("DE"))
                    .get()
                    .extracting(TownFile::state)
                    .isEqualTo(new TownFile.State.Failed(NOW, "download.geonames.org did not answer"));
        }
    }

    @Nested
    class CityAndRegionOfOneName {

        private static final PlaceStep ZURICH_REGION = PlaceStep.region("CH-ZH", "Zürich");

        private Place region(String code) {
            return places.findAll().stream()
                    .filter(place -> code.equals(place.code()))
                    .findFirst()
                    .orElseThrow();
        }

        private Place zurichRegionIn(Place country) {
            return stored(PlaceFixture.region()
                    .withParentId(country.id())
                    .withName("Zürich")
                    .withCode("CH-ZH"));
        }

        @Test
        void newRegionOverACityOfItsName_takesTheCityIn() {
            Place zurich = cityIn(switzerland(), "Zürich");
            spelling(PlaceAliasFixture.create().withRaw("Kanton Zürich"));

            PlaceAlias marked = resolve("kanton zurich", List.of(SWITZERLAND, ZURICH_REGION));

            assertThat(marked.state().placeIds()).containsExactly(zurich.id());
            assertThat(places.get(zurich.id()).parentId())
                    .isEqualTo(region("CH-ZH").id());
            assertThat(places.findAll()).extracting(Place::name).containsExactly("Switzerland", "Zürich", "Zürich");
        }

        @Test
        void newRegionOverACityOfItsName_leavesTheSpellingsAndVacanciesOfTheCity() {
            Place zurich = cityIn(switzerland(), "Zürich");
            spelling(PlaceAliasFixture.create().withRaw("Zurich").resolved(zurich.id()));
            Vacancy vacancy = vacancyIn("v1", "Zurich", zurich.id());
            spelling(PlaceAliasFixture.create().withRaw("Kanton Zürich"));

            resolve("kanton zurich", List.of(SWITZERLAND, ZURICH_REGION));

            assertThat(places.getAlias("zurich").state().placeIds()).containsExactly(zurich.id());
            VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces(zurich.id());
        }

        @Test
        void pathThroughANewRegionOverACityOfItsName_makesTheRestInTheRegion() {
            cityIn(switzerland(), "Zürich");
            spelling(PlaceAliasFixture.create().withRaw("Winterthur"));

            resolve("winterthur", List.of(SWITZERLAND, ZURICH_REGION, PlaceStep.city("Winterthur")));

            String region = region("CH-ZH").id();
            assertThat(places.findAll())
                    .filteredOn(Place::kind, PlaceKind.CITY)
                    .extracting(Place::name, Place::parentId)
                    .containsExactly(tuple("Winterthur", region), tuple("Zürich", region));
        }

        @Test
        void cityNamedLikeARegionHoldingItsCity_givesThatCity() {
            Place country = switzerland();
            Place zurich = cityIn(zurichRegionIn(country), "Zürich");
            spelling(PlaceAliasFixture.create().withRaw("Zurich"));

            PlaceAlias marked = resolve("zurich", List.of(SWITZERLAND, PlaceStep.city("Zürich")));

            assertThat(marked.state().placeIds()).containsExactly(zurich.id());
            assertThat(places.findAll()).hasSize(3);
        }

        @Test
        void cityNamedLikeARegionWithoutItsCity_isMadeInTheRegionAndTakesOverItsSpellings() {
            Place region = zugRegionIn(switzerland());
            spelling(PlaceAliasFixture.create().withRaw("Kanton Zug").resolved(region.id()));
            spelling(PlaceAliasFixture.create().withRaw("Zug"));

            PlaceAlias marked = resolve("zug", List.of(SWITZERLAND, PlaceStep.city("Zug")));

            Place zug = city("Zug");
            assertThat(zug.parentId()).isEqualTo(region.id());
            assertThat(marked.state().placeIds()).containsExactly(zug.id());
            assertThat(places.getAlias("kanton zug").state().placeIds()).containsExactly(zug.id());
        }

        @Test
        void cityRenamedLikeARegionBesideIt_isRefused() {
            Place country = switzerland();
            zugRegionIn(country);
            Place cham = cityIn(country, "Cham");

            assertThatThrownBy(() -> service.edit(cham.id(), new PlaceEdit("Zug", null, false), 0L))
                    .isInstanceOf(DuplicatePlaceException.class);
        }

        @Test
        void cityMovedBesideARegionOfItsName_isRefused() {
            Place country = switzerland();
            Place region = zugRegionIn(country);
            Place zug = cityIn(region, "Zug");
            Place other = stored(PlaceFixture.region()
                    .withParentId(country.id())
                    .withName("Luzern")
                    .withCode("CH-LU"));
            Place lost = cityIn(other, "Zug");

            assertThatThrownBy(() -> service.edit(lost.id(), new PlaceEdit(null, country.id(), false), 0L))
                    .isInstanceOf(DuplicatePlaceException.class);
            assertThat(places.get(zug.id()).parentId()).isEqualTo(region.id());
        }
    }

    @Nested
    class Delete {

        @Test
        void placeNothingHolds_isDeleted() {
            Place cham = cityIn(zugRegionIn(switzerland()), "Cham");

            service.delete(cham.id(), 0L);

            assertThat(places.findById(cham.id())).isEmpty();
        }

        @Test
        void cityNamedLikeItsRegion_goesWithTheRegion() {
            Place region = zugRegionIn(switzerland());
            Place zug = cityIn(region, "Zug");

            service.delete(zug.id(), 0L);

            assertThat(places.findAll()).extracting(Place::name).containsExactly("Switzerland");
        }

        @Test
        void country_goesWithTheFileOfItsTowns() {
            Place country = service.create(List.of(SWITZERLAND), Actor.USER);

            service.delete(country.id(), country.version());

            assertThat(towns.findFile("CH")).isEmpty();
            assertThat(towns.findTownsNamed("CH", "magenwil")).isEmpty();
        }

        @Test
        void placeWithVacanciesAndALocation_isRefusedSayingWhatHoldsIt() {
            Place cham = cityIn(zugRegionIn(switzerland()), "Cham");
            vacancyIn("v1", "Cham", cham.id());
            sourceSearching(new SourceLocation("Cham", cham.id()));

            assertThatThrownBy(() -> service.delete(cham.id(), 0L))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessage("Cham cannot be deleted: it has vacancies and is used by a location of jobs.ch.");
            assertThat(places.findById(cham.id())).isPresent();
        }

        @Test
        void cityNamedLikeItsRegionWithOtherPlacesInIt_isRefused() {
            Place region = zugRegionIn(switzerland());
            Place zug = cityIn(region, "Zug");
            cityIn(region, "Cham");

            assertThatThrownBy(() -> service.delete(zug.id(), 0L))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessage("Zug cannot be deleted: it has places in it.");
        }

        @Test
        void staleVersion_isRefused() {
            Place cham = cityIn(switzerland(), "Cham");

            assertThatThrownBy(() -> service.delete(cham.id(), 3L)).isInstanceOf(ConcurrentUpdateException.class);
        }
    }

    @Nested
    class Overview {

        @Test
        void place_comesWithItsSpellingsAndWhatHoldsIt() {
            Place bern = cityIn(switzerland(), "Bern");
            PlaceAlias spelling =
                    spelling(PlaceAliasFixture.create().withRaw("Berne").resolved(bern.id()));
            vacancyIn("v1", "Berne", bern.id());

            List<PlaceEntry> entries = service.overview().places();

            assertThat(entries)
                    .last()
                    .isEqualTo(new PlaceEntry(
                            bern, List.of(spelling), new PlaceHolds(true, true, false, List.of()), null));
        }

        @Test
        void cityNamedLikeItsRegion_isHeldByThePlacesOfTheRegion() {
            Place region = zugRegionIn(switzerland());
            Place zug = cityIn(region, "Zug");
            cityIn(region, "Cham");

            List<PlaceEntry> entries = service.overview().places();

            assertThat(entries)
                    .filteredOn(entry -> entry.place().equals(zug))
                    .singleElement()
                    .extracting(PlaceEntry::heldBy)
                    .isEqualTo(new PlaceHolds(false, false, true, List.of()));
        }

        @Test
        void placeOfALocation_isHeldByItsSource() {
            Place country = switzerland();
            sourceSearching(new SourceLocation("Switzerland", country.id()));

            List<PlaceEntry> entries = service.overview().places();

            assertThat(entries)
                    .first()
                    .extracting(PlaceEntry::heldBy)
                    .isEqualTo(new PlaceHolds(false, false, false, List.of("jobs.ch")));
        }

        @Test
        void countryWithoutAFileOfTowns_saysNothingOfThem() {
            switzerland();

            List<PlaceEntry> entries = service.overview().places();

            assertThat(entries).first().extracting(PlaceEntry::towns).isNull();
        }

        @Test
        void countryAddedFromItsCode_hasItsTownsDownloaded() {
            service.create(List.of(SWITZERLAND), Actor.USER);

            List<PlaceEntry> entries = service.overview().places();

            assertThat(entries)
                    .first()
                    .extracting(PlaceEntry::towns)
                    .isEqualTo(new TownFile.State.Ready(NOW, 13200, false));
        }

        @Test
        void unresolved_listsAMarkTheUserTookOffUntilTheySetThePlace() {
            Place bern = cityIn(switzerland(), "Bern");
            spelling(PlaceAliasFixture.create().withRaw("Bern").resolved(bern.id()));
            spelling(PlaceAliasFixture.create().withRaw("Cham"));
            Vacancy vacancy = vacancyIn("v1", "Bern", bern.id());

            service.unmark("bern");

            assertThat(service.unresolved())
                    .extracting(entry -> entry.spelling().key(), SpellingEntry::vacancies)
                    .containsExactly(tuple("bern", 1L));

            service.resolve("bern", new PlaceAnswer.Located(List.of(List.of(PlaceStep.known(bern.id())))), Actor.USER);

            assertThat(service.unresolved()).isEmpty();
            VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces(bern.id());
        }

        @Test
        void unresolved_spellingThatGetsNoPlace_isLeftOut() {
            spelling(PlaceAliasFixture.create().withRaw("Opportunity").noPlace());
            vacancyIn("v1", "Opportunity");

            assertThat(service.unresolved()).isEmpty();
        }

        @Test
        void withoutPlace_listsOnlySpellingsThatGetNoPlaceWithAnExample() {
            spelling(PlaceAliasFixture.create().withRaw("Opportunity").noPlace());
            spelling(PlaceAliasFixture.create().withRaw("Mon").noPlace());
            spelling(PlaceAliasFixture.create().withRaw("Remote").remote());
            spelling(PlaceAliasFixture.create().withRaw("Nowhere").unsure());
            vacancyIn("v1", "Opportunity");
            Vacancy later = vacancyIn("v2", "Opportunity");

            List<SpellingEntry> withoutPlace = service.withoutPlace();

            assertThat(withoutPlace)
                    .extracting(
                            entry -> entry.spelling().key(),
                            SpellingEntry::vacancies,
                            entry -> Optional.ofNullable(entry.example())
                                    .map(Vacancy::id)
                                    .orElse(null))
                    .containsExactly(tuple("mon", 0L, null), tuple("opportunity", 2L, later.id()));
        }

        @Test
        void unresolved_listsUnsureAndAmbiguousWithAnExample() {
            spelling(PlaceAliasFixture.create().withRaw("Buchs").ambiguous());
            spelling(PlaceAliasFixture.create().withRaw("Nowhere").unsure());
            spelling(PlaceAliasFixture.create().withRaw("Cham"));
            vacancyIn("v1", "Buchs");
            Vacancy later = vacancyIn("v2", "Buchs");

            List<SpellingEntry> unresolved = service.unresolved();

            assertThat(unresolved)
                    .extracting(
                            entry -> entry.spelling().key(),
                            SpellingEntry::vacancies,
                            entry -> Optional.ofNullable(entry.example())
                                    .map(Vacancy::id)
                                    .orElse(null))
                    .containsExactly(tuple("buchs", 2L, later.id()), tuple("nowhere", 0L, null));
        }
    }

    private static final class AnotherInstanceMakesItFirst extends ForwardingPlaceRepository {

        private final FakePlaceRepository places;

        AnotherInstanceMakesItFirst(FakePlaceRepository places) {
            super(places);
            this.places = places;
        }

        @Override
        public Place insert(Place place) {
            places.insert(place);
            throw new DuplicatePlaceException(place.name());
        }
    }
}
