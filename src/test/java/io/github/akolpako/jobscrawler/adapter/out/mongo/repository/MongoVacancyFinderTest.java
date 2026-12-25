package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.VacancyDocument;
import io.github.akolpako.jobscrawler.application.fake.StoredVacancies;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySearch;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySummary;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FilterResultFixture;
import io.github.akolpako.jobscrawler.domain.fixture.Journey;
import io.github.akolpako.jobscrawler.domain.fixture.Journeys;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.SourceRef;
import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancySnapshot;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.bson.types.ObjectId;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoOperations;

@MongoSliceTest
class MongoVacancyFinderTest {

    private static final Instant NOW = Instant.parse("2026-11-14T08:00:00Z");
    private static final TitleRules RULES =
            new TitleRules(List.of("engineer", "entwickler"), List.of("junior"), List.of());
    private static final Paging FIRST_PAGE = new Paging(0, 10);

    @Autowired
    private MongoVacancyFinder finder;

    @Autowired
    private MongoVacancyRepository repository;

    @Autowired
    private MongoCompanyRepository companies;

    @Autowired
    private MongoOperations mongo;

    private Vacancy storedAsIs(VacancyFixture fixture) {
        return mongo.insert(VacancyDocument.from(fixture.withVersion(null).build(), new ObjectId().toHexString()))
                .toDomain();
    }

    private Vacancy postedOn(String externalId, String role, @Nullable LocalDate postedAt) {
        VacancyCardFixture card =
                VacancyCardFixture.create().withExternalId(externalId).withRole(role);
        return stored(postedAt == null ? card.withoutPostedAt() : card.withPostedAt(postedAt));
    }

    private Vacancy stored(VacancyCardFixture card) {
        return repository.insert(Vacancy.discover(card.build(), RULES, null, NOW));
    }

    private Vacancy stored(String externalId, String role) {
        return stored(VacancyCardFixture.create().withExternalId(externalId).withRole(role));
    }

    private Vacancy fetched(String externalId, String role) {
        Vacancy vacancy = stored(externalId, role);
        vacancy.attachText("We build payment systems in Java.", Attrs.NONE, NOW);
        repository.update(vacancy);
        return vacancy;
    }

    private void postedByRenamedCompany() {
        Company company = companies.insert(CompanyFixture.create()
                .unsaved()
                .withName("Gelbe Post AG")
                .withAliases("Alte Post AG")
                .build());
        repository.insert(Vacancy.discover(
                VacancyCardFixture.create()
                        .withExternalId("a1")
                        .withRole("Java Engineer")
                        .withCompany("Example AG")
                        .build(),
                RULES,
                company.id(),
                NOW));
        stored(VacancyCardFixture.create()
                .withExternalId("a2")
                .withRole("Kotlin Engineer")
                .withCompany("Sample SA"));
    }

    private List<String> roles(VacancySearch search) {
        return finder.search(search, FIRST_PAGE).items().stream()
                .map(VacancySummary::role)
                .toList();
    }

    @Test
    void search_samePostingDate_returnsNewestStoredFirst() {
        stored("a1", "Java Engineer");
        stored("a2", "Kotlin Engineer");

        List<String> roles = roles(VacancySearch.ALL);

        assertThat(roles).containsExactly("Kotlin Engineer", "Java Engineer");
    }

    @Test
    void search_storedVacancy_returnsSummaryWithAllFields() {
        Vacancy vacancy = stored("a1", "Java Engineer");
        vacancy.attachText("We build payment systems in Java.", Attrs.NONE, NOW);
        vacancy.locate(List.of(PlaceFixture.ZUG));
        repository.update(vacancy);

        ResultPage<VacancySummary> page = finder.search(VacancySearch.ALL, FIRST_PAGE);

        assertThat(page.items())
                .singleElement()
                .isEqualTo(new VacancySummary(
                        vacancy.id(),
                        vacancy.company(),
                        vacancy.companyId(),
                        vacancy.role(),
                        vacancy.city(),
                        List.of(PlaceFixture.ZUG),
                        VacancyStatus.FETCHED,
                        vacancy.sources(),
                        vacancy.attrs(),
                        vacancy.postedAt(),
                        null,
                        null,
                        List.of(),
                        List.of(),
                        List.of(),
                        null,
                        false,
                        null,
                        null));
    }

    @Test
    void search_filteredMarkedAndFlagged_returnsItsRulesMarksAndFlags() {
        storedAsIs(VacancyFixture.create()
                .filteredBy("language", "German C1", 1)
                .withMarks(new Mark("salary", null), new Mark("other", "Team size"))
                .withFlags("quote_not_found"));

        ResultPage<VacancySummary> page = finder.search(VacancySearch.ALL, FIRST_PAGE);

        assertThat(page.items())
                .singleElement()
                .extracting(VacancySummary::ruleKeys, VacancySummary::marks, VacancySummary::flags)
                .containsExactly(
                        List.of("language"),
                        List.of(new Mark("salary", null), new Mark("other", "Team size")),
                        List.of("quote_not_found"));
    }

    @Test
    void search_filteredWithFoundForOneOfTwoRules_returnsTheRulesWithTheirFound() {
        storedAsIs(VacancyFixture.create()
                .filteredBy(
                        List.of(
                                FilterResultFixture.rule("employment", "Contract for 6 months"),
                                FilterResultFixture.rule("language", "Deutsch C1", "German C1")),
                        1));

        ResultPage<VacancySummary> page = finder.search(VacancySearch.ALL, FIRST_PAGE);

        assertThat(page.items())
                .singleElement()
                .extracting(VacancySummary::rules)
                .isEqualTo(List.of(
                        FilterResultFixture.rule("employment", "Contract for 6 months"),
                        FilterResultFixture.rule("language", "Deutsch C1", "German C1")));
    }

    @Test
    void search_differentPostingDates_returnsNewestPostedFirstAndUndatedLast() {
        postedOn("a1", "Undated Engineer", null);
        postedOn("a2", "Old Engineer", LocalDate.of(2026, 10, 1));
        postedOn("a3", "Fresh Engineer", LocalDate.of(2026, 11, 13));
        postedOn("a4", "Middle Engineer", LocalDate.of(2026, 11, 1));

        assertThat(roles(VacancySearch.ALL))
                .containsExactly("Fresh Engineer", "Middle Engineer", "Old Engineer", "Undated Engineer");
    }

    @Test
    void search_vacancyOnTwoSources_sortsByItsEarliestDate() {
        Vacancy reposted = postedOn("a1", "Reposted Engineer", LocalDate.of(2026, 10, 1));
        List<SourceRef> sources = new ArrayList<>(reposted.sources());
        sources.add(new SourceRef(
                "linkedin", "b1", "https://www.linkedin.com/jobs/view/b1/", LocalDate.of(2026, 11, 14), NOW));
        mongo.save(VacancyDocument.from(
                Vacancy.restore(new VacancySnapshot(
                        reposted.id(),
                        null,
                        null,
                        reposted.role(),
                        null,
                        sources,
                        null,
                        reposted.attrs(),
                        reposted.state(),
                        reposted.evaluation(),
                        reposted.history(),
                        List.of(),
                        null,
                        null,
                        null,
                        null,
                        List.of(),
                        false,
                        reposted.version())),
                reposted.id()));
        postedOn("a2", "Middle Engineer", LocalDate.of(2026, 11, 1));

        ResultPage<VacancySummary> page = finder.search(VacancySearch.ALL, FIRST_PAGE);

        assertThat(page.items())
                .extracting(VacancySummary::role, VacancySummary::postedAt)
                .containsExactly(
                        tuple("Middle Engineer", LocalDate.of(2026, 11, 1)),
                        tuple("Reposted Engineer", LocalDate.of(2026, 10, 1)));
    }

    @Test
    void search_byGroup_returnsVacanciesRatedIntoItWithScores() {
        storedAsIs(
                VacancyFixture.create().withIdAndSource("x1").withRole("Green").rated(Band.GREEN, 1));
        storedAsIs(
                VacancyFixture.create().withIdAndSource("x2").withRole("Yellow").rated(Band.YELLOW, 1));

        List<VacancySummary> items =
                finder.search(build(search().group("green")), FIRST_PAGE).items();

        assertThat(items)
                .extracting(VacancySummary::role, VacancySummary::group, VacancySummary::score)
                .containsExactly(tuple("Green", "green", 85));
    }

    @Test
    void search_watchGroup_returnsRatedWatchedVacanciesWithScores() {
        storedAsIs(
                VacancyFixture.create().withIdAndSource("x1").withRole("Open").rated(Band.GREEN, 1));
        storedAsIs(VacancyFixture.create()
                .withIdAndSource("x2")
                .withRole("Watched")
                .rated(Band.YELLOW, 1)
                .watched());
        storedAsIs(VacancyFixture.create()
                .withIdAndSource("x3")
                .withRole("Waiting")
                .passed(1)
                .watched());

        List<VacancySummary> items = finder.search(build(search().group(VacancySearch.WATCH_GROUP)), FIRST_PAGE)
                .items();

        assertThat(items)
                .extracting(VacancySummary::role, VacancySummary::group, VacancySummary::score, VacancySummary::watched)
                .containsExactly(tuple("Watched", "yellow", 63, true));
    }

    @Test
    void search_watchGroupAndCompany_returnsBoth() {
        storedAsIs(VacancyFixture.create()
                .withIdAndSource("x1")
                .withRole("Other")
                .withCompany("c1", "Other AG")
                .rated(Band.GREEN, 1)
                .watched());
        storedAsIs(VacancyFixture.create()
                .withIdAndSource("x2")
                .withRole("Watched")
                .withCompany("c2", "Watched AG")
                .rated(Band.YELLOW, 1)
                .watched());

        List<String> roles =
                roles(build(search().group(VacancySearch.WATCH_GROUP).companyId("c2")));

        assertThat(roles).containsExactly("Watched");
    }

    @Test
    void search_ratedGroup_leavesOutVacanciesWithoutRating() {
        storedAsIs(VacancyFixture.create()
                .withIdAndSource("x1")
                .withRole("Open")
                .withPostedAt(LocalDate.of(2026, 11, 10))
                .rated(Band.GREEN, 1));
        storedAsIs(VacancyFixture.create()
                .withIdAndSource("x2")
                .withRole("Watched")
                .withPostedAt(LocalDate.of(2026, 11, 12))
                .rated(Band.YELLOW, 1)
                .watched());
        storedAsIs(VacancyFixture.create()
                .withIdAndSource("x3")
                .withRole("Closed before its text")
                .closedBeforeText());

        List<String> roles = roles(build(search().group(VacancySearch.RATED_GROUP)));

        assertThat(roles).containsExactly("Watched", "Open");
    }

    @Test
    void search_byBand_leavesOutVacanciesWatchedByUser() {
        storedAsIs(
                VacancyFixture.create().withIdAndSource("x1").withRole("Open").rated(Band.GREEN, 1));
        storedAsIs(VacancyFixture.create()
                .withIdAndSource("x2")
                .withRole("Watched")
                .rated(Band.GREEN, 1)
                .watched());

        List<String> roles = roles(build(search().group("green")));

        assertThat(roles).containsExactly("Open");
    }

    @Test
    void search_byGroup_returnsHighestScoreFirst() {
        storedAsIs(VacancyFixture.create()
                .withIdAndSource("x1")
                .withRole("Lower")
                .withPostedAt(LocalDate.of(2026, 11, 16))
                .ratedAs(Rating.scored(List.of(1), List.of(), "Lead.", new Score(2, 81)), 1));
        storedAsIs(VacancyFixture.create()
                .withIdAndSource("x2")
                .withRole("Higher")
                .withPostedAt(LocalDate.of(2026, 11, 1))
                .ratedAs(Rating.scored(List.of(1, 2), List.of(), "Lead.", new Score(5, 95)), 1));

        List<String> roles = roles(build(search().group("green")));

        assertThat(roles).containsExactly("Higher", "Lower");
    }

    @Test
    void search_byBandAndEvaluatedSince_returnsTheBandEvaluatedFromThen() {
        storedAsIs(VacancyFixture.create()
                .withIdAndSource("x1")
                .withRole("Earlier")
                .rated(Band.RED, 1));
        storedAsIs(VacancyFixture.create()
                .withIdAndSource("x2")
                .withRole("Later")
                .rated(Band.RED, 1)
                .withEvaluatedAt(VacancyFixture.EVALUATED_AT.plusSeconds(60)));
        storedAsIs(VacancyFixture.create()
                .withIdAndSource("x3")
                .withRole("Other band")
                .rated(Band.GREEN, 1)
                .withEvaluatedAt(VacancyFixture.EVALUATED_AT.plusSeconds(60)));
        VacancySearch redOfTheLaterRun = new VacancySearch(
                Set.of(), null, null, VacancyFixture.EVALUATED_AT.plusSeconds(60), "red", null, null, null, false);

        List<VacancySummary> items = finder.search(redOfTheLaterRun, FIRST_PAGE).items();

        assertThat(items).extracting(VacancySummary::role).containsExactly("Later");
    }

    @Test
    void search_byCriterion_returnsVacanciesThatFilterRejected() {
        storedAsIs(VacancyFixture.create()
                .withIdAndSource("x1")
                .withRole("German")
                .filteredBy("language", "Deutsch C1", 1));
        storedAsIs(VacancyFixture.create()
                .withIdAndSource("x2")
                .withRole("Blocked")
                .companyBlocked());

        List<VacancySummary> items =
                finder.search(build(search().criterion("language")), FIRST_PAGE).items();

        assertThat(items)
                .extracting(VacancySummary::role, VacancySummary::ruleKeys)
                .containsExactly(tuple("German", List.of("language")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"employment", "language"})
    void search_byEitherOfTwoRules_findsTheVacancyWithBoth(String criterion) {
        storedAsIs(VacancyFixture.create()
                .withIdAndSource("x1")
                .withRole("Contract in German")
                .filteredBy(
                        List.of(
                                FilterResultFixture.rule("employment", "Contract for 6 months"),
                                FilterResultFixture.rule("language", "Deutsch C1")),
                        1));
        storedAsIs(
                VacancyFixture.create().withIdAndSource("x2").withRole("Remote").filteredBy("office", "Remote", 1));

        List<VacancySummary> items =
                finder.search(build(search().criterion(criterion)), FIRST_PAGE).items();

        assertThat(items)
                .extracting(VacancySummary::role, VacancySummary::ruleKeys)
                .containsExactly(tuple("Contract in German", List.of("employment", "language")));
    }

    @Test
    void search_filtered_listsEveryVacancyCountFilteredByRulesCounts() {
        storedAsIs(VacancyFixture.create().withIdAndSource("f1").filteredBy("language", "German C1", 1));
        storedAsIs(VacancyFixture.create().withIdAndSource("f2").filteredByCard("language", "German C1", 1));
        storedAsIs(VacancyFixture.create().withIdAndSource("f3").companyBlocked());

        Map<List<String>, Integer> counts = repository.countFilteredByRules();

        assertThat(counts)
                .containsExactlyInAnyOrderEntriesOf(Map.of(List.of("language"), 2, List.of("company_blocked"), 1));
        assertThat(finder.search(filtered(null), FIRST_PAGE).total()).isEqualTo(3);
        assertThat(finder.search(filtered("language"), FIRST_PAGE).total()).isEqualTo(2);
    }

    private static VacancySearch filtered(@Nullable String criterion) {
        return new VacancySearch(Set.of(VacancyStatus.FILTERED), null, null, null, null, null, criterion, null, false);
    }

    @Test
    void search_byCompany_returnsVacanciesOfThatCompany() {
        storedAsIs(
                VacancyFixture.create().withIdAndSource("x1").withRole("Mine").withCompany("c1", "One AG"));
        storedAsIs(
                VacancyFixture.create().withIdAndSource("x2").withRole("Other").withCompany("c2", "Two AG"));

        assertThat(roles(search().companyId("c1"))).containsExactly("Mine");
    }

    @Test
    void search_byLaunch_returnsVacanciesThatLaunchFound() {
        storedAsIs(
                VacancyFixture.create().withIdAndSource("x1").withRole("First").withLaunchId("launch-1"));
        storedAsIs(
                VacancyFixture.create().withIdAndSource("x2").withRole("Second").withLaunchId("launch-2"));

        assertThat(roles(search().launchId("launch-2"))).containsExactly("Second");
    }

    @Test
    void search_untranslated_skipsTranslatedAndEnglishVacancies() {
        storedAsIs(VacancyFixture.create()
                .withIdAndSource("x1")
                .withRole("German")
                .rated(Band.GREEN, 1)
                .withTranslation(new Translation("de", MainLanguage.EN, "We build payment systems.", NOW)));
        storedAsIs(VacancyFixture.create()
                .withIdAndSource("x2")
                .withRole("English")
                .rated(Band.GREEN, 1)
                .withTranslation(new Translation("en", MainLanguage.EN, null, NOW)));
        storedAsIs(VacancyFixture.create()
                .withIdAndSource("x3")
                .withRole("Waiting")
                .rated(Band.GREEN, 1));

        assertThat(roles(search().untranslated())).containsExactly("Waiting");
    }

    @Test
    void search_titleRejected_hasFailWord() {
        stored("a1", "Junior Engineer");

        assertThat(finder.search(VacancySearch.ALL, FIRST_PAGE).items())
                .singleElement()
                .extracting(VacancySummary::titleMatch)
                .isEqualTo("junior");
    }

    private static SearchBuilder search() {
        return new SearchBuilder();
    }

    private static final class SearchBuilder {

        private @Nullable String group;
        private @Nullable String companyId;
        private @Nullable String criterion;
        private @Nullable String launchId;
        private boolean untranslated;

        SearchBuilder untranslated() {
            this.untranslated = true;
            return this;
        }

        SearchBuilder group(String group) {
            this.group = group;
            return this;
        }

        SearchBuilder companyId(String companyId) {
            this.companyId = companyId;
            return this;
        }

        SearchBuilder criterion(String criterion) {
            this.criterion = criterion;
            return this;
        }

        SearchBuilder launchId(String launchId) {
            this.launchId = launchId;
            return this;
        }
    }

    private List<String> roles(SearchBuilder search) {
        return finder.search(build(search), FIRST_PAGE).items().stream()
                .map(VacancySummary::role)
                .toList();
    }

    private static VacancySearch build(SearchBuilder search) {
        return new VacancySearch(
                Set.of(),
                null,
                null,
                null,
                search.group,
                search.companyId,
                search.criterion,
                search.launchId,
                search.untranslated);
    }

    @Test
    void search_byStatuses_returnsVacanciesInAnyOfThem() {
        stored("a1", "Java Engineer");
        stored("a2", "Junior Java Engineer");
        fetched("a3", "Senior Java Engineer");

        List<String> roles =
                roles(new VacancySearch(Set.of(VacancyStatus.TITLE_REJECTED, VacancyStatus.FETCHED), null, null));

        assertThat(roles).containsExactly("Senior Java Engineer", "Junior Java Engineer");
    }

    @Test
    void search_bySource_returnsVacanciesOfThatSource() {
        stored(VacancyCardFixture.create()
                .withSource("jobsch")
                .withExternalId("a1")
                .withRole("Java Engineer"));
        stored(VacancyCardFixture.create()
                .withSource("linkedin")
                .withExternalId("b1")
                .withRole("Kotlin Engineer"));

        List<String> roles = roles(new VacancySearch(Set.of(), "linkedin", null));

        assertThat(roles).containsExactly("Kotlin Engineer");
    }

    @Test
    void search_byTextInRole_ignoresCase() {
        stored("a1", "Java Softwareentwickler");
        stored("a2", "Kotlin Engineer");

        List<String> roles = roles(new VacancySearch(Set.of(), null, "ENTWICKLER"));

        assertThat(roles).containsExactly("Java Softwareentwickler");
    }

    @Test
    void search_byTextInCompany_returnsVacanciesOfThatCompany() {
        stored(VacancyCardFixture.create()
                .withExternalId("a1")
                .withRole("Java Engineer")
                .withCompany("Example AG"));
        stored(VacancyCardFixture.create()
                .withExternalId("a2")
                .withRole("Java Engineer")
                .withCompany("Sample SA"));

        List<String> companies = finder.search(new VacancySearch(Set.of(), null, "sample"), FIRST_PAGE).items().stream()
                .map(VacancySummary::company)
                .toList();

        assertThat(companies).containsExactly("Sample SA");
    }

    @ParameterizedTest
    @ValueSource(strings = {"gelbe post", "ALTE POST"})
    void search_byNameOrAliasOfTheLinkedCompany_returnsItsVacancies(String text) {
        postedByRenamedCompany();

        List<String> roles = roles(new VacancySearch(Set.of(), null, text));

        assertThat(roles).containsExactly("Java Engineer");
    }

    @Test
    void search_textWithRegexCharacters_matchesLiterally() {
        stored("a1", "C++ Engineer");
        stored("a2", "C Engineer");

        List<String> roles = roles(new VacancySearch(Set.of(), null, "c++"));

        assertThat(roles).containsExactly("C++ Engineer");
    }

    @Test
    void search_secondPage_returnsRestWithTotal() {
        stored("a1", "Java Engineer");
        stored("a2", "Kotlin Engineer");
        stored("a3", "Scala Engineer");

        ResultPage<VacancySummary> page = finder.search(VacancySearch.ALL, new Paging(1, 2));

        assertThat(page)
                .extracting(p -> p.items().stream().map(VacancySummary::role).toList(), ResultPage::total)
                .containsExactly(List.of("Java Engineer"), 3L);
    }

    @Test
    void search_filteredPage_countsOnlyMatchingVacancies() {
        stored("a1", "Java Engineer");
        stored("a2", "Junior Java Engineer");

        ResultPage<VacancySummary> page =
                finder.search(new VacancySearch(Set.of(VacancyStatus.DISCOVERED), null, null), FIRST_PAGE);

        assertThat(page.total()).isEqualTo(1);
    }

    @Test
    void search_evaluatedSince_returnsVacanciesEvaluatedFromThen() {
        stored("a1", "Java Engineer");
        Vacancy discovered = stored("a2", "Kotlin Engineer");
        repository.update(VacancyFixture.create()
                .withId(discovered.id())
                .withExternalId("a2")
                .withRole("Kotlin Engineer")
                .filteredBy("language", "German C1", 1)
                .build());

        List<String> roles = roles(new VacancySearch(Set.of(), null, null, VacancyFixture.EVALUATED_AT));

        assertThat(roles).containsExactly("Kotlin Engineer");
    }

    @Test
    void search_evaluatedWithinTheMillisecondOfSince_returnsIt() {
        storedAsIs(VacancyFixture.create()
                .withRole("Right after")
                .rated(Band.GREEN, 1)
                .withEvaluatedAt(VacancyFixture.EVALUATED_AT.plusNanos(700_000)));

        List<String> roles = roles(new VacancySearch(Set.of(), null, null, VacancyFixture.EVALUATED_AT));

        assertThat(roles).containsExactly("Right after");
    }

    @Test
    void search_evaluatedSinceLater_returnsNothing() {
        Vacancy discovered = stored("a1", "Java Engineer");
        repository.update(VacancyFixture.create()
                .withId(discovered.id())
                .withExternalId("a1")
                .filteredBy("language", "German C1", 1)
                .build());

        List<String> roles = roles(new VacancySearch(Set.of(), null, null, VacancyFixture.EVALUATED_AT.plusSeconds(1)));

        assertThat(roles).isEmpty();
    }

    @Nested
    class ShortlistedAt {

        private static final Instant DISCOVERED_AT = Instant.parse("2026-10-01T08:00:00Z");
        private static final Instant FIRST_SHORTLISTED_AT = Instant.parse("2026-11-02T08:00:00Z");
        private static final Instant SHORTLISTED_AGAIN_AT = Instant.parse("2026-11-05T08:00:00Z");

        private final Journeys journeys = new Journeys();

        private Journey rated() {
            return journeys.discovered("Java Engineer", "company-1", "Example AG", DISCOVERED_AT)
                    .rated(Band.GREEN);
        }

        private Optional<Instant> shortlistedAt(Journey journey) {
            StoredVacancies.store(repository, journey);
            return finder.search(VacancySearch.ALL, FIRST_PAGE).items().stream()
                    .map(VacancySummary::shortlistedAt)
                    .filter(Objects::nonNull)
                    .findFirst();
        }

        @Test
        void search_shortlistedAgain_returnsTheLatestTime() {
            Journey journey = rated().at(FIRST_SHORTLISTED_AT)
                    .shortlisted()
                    .backToReview()
                    .at(SHORTLISTED_AGAIN_AT)
                    .shortlisted();

            assertThat(shortlistedAt(journey)).contains(SHORTLISTED_AGAIN_AT);
        }

        @Test
        void search_appliedSince_keepsTheTimeOfShortlisting() {
            Journey journey = rated().at(FIRST_SHORTLISTED_AT).shortlisted().applied();

            assertThat(shortlistedAt(journey)).contains(FIRST_SHORTLISTED_AT);
        }

        @Test
        void search_neverShortlisted_returnsNone() {
            Journey journey = rated();

            assertThat(shortlistedAt(journey)).isEmpty();
        }
    }

    @Nested
    class ClosedInPreparationSince {

        private static final Instant SINCE = Instant.parse("2026-10-15T08:00:00Z");
        private static final Instant DISCOVERED_AT = Instant.parse("2026-10-01T08:00:00Z");
        private static final Instant CLOSED_AT = Instant.parse("2026-11-10T08:00:00Z");

        private final Journeys journeys = new Journeys();

        private Journey discovered(String role) {
            return journeys.discovered(role, "company-1", "Example AG", DISCOVERED_AT);
        }

        private void closedAt(Journey journey, Instant at) {
            StoredVacancies.store(repository, journey.at(at).closed());
        }

        @Test
        void closedInPreparationSince_closedWhilePrepared_returnsItsRatingAndDayOfClosing() {
            closedAt(discovered("Ready, Software Engineer").prepared(), CLOSED_AT);

            List<VacancySummary> items =
                    finder.closedInPreparationSince(SINCE, FIRST_PAGE).items();

            assertThat(items)
                    .extracting(
                            VacancySummary::role,
                            VacancySummary::status,
                            VacancySummary::score,
                            VacancySummary::criteriaVersion,
                            VacancySummary::closedAt)
                    .containsExactly(tuple("Ready, Software Engineer", VacancyStatus.CLOSED, 84, 1, CLOSED_AT));
        }

        @Test
        void closedInPreparationSince_closedFromNewOrBeforeSince_leavesThemOut() {
            closedAt(discovered("Closed in Review, Software Engineer").rated(Band.GREEN), CLOSED_AT);
            closedAt(discovered("Closed long ago, Software Engineer").shortlisted(), SINCE.minusSeconds(60));
            StoredVacancies.store(
                    repository, discovered("Still in work, Software Engineer").preparing());
            closedAt(discovered("Closed in work, Software Engineer").preparing(), CLOSED_AT);

            ResultPage<VacancySummary> page = finder.closedInPreparationSince(SINCE, FIRST_PAGE);

            assertThat(page.items())
                    .extracting(VacancySummary::role)
                    .containsExactly("Closed in work, Software Engineer");
            assertThat(page.total()).isEqualTo(1);
        }

        @Test
        void closedInPreparationSince_severalClosed_returnsLatestClosedFirst() {
            closedAt(discovered("Closed first, Software Engineer").shortlisted(), CLOSED_AT.minusSeconds(3600));
            closedAt(discovered("Closed last, Software Engineer").shortlisted(), CLOSED_AT);
            closedAt(discovered("Closed between, Software Engineer").prepared(), CLOSED_AT.minusSeconds(60));

            List<VacancySummary> items =
                    finder.closedInPreparationSince(SINCE, FIRST_PAGE).items();

            assertThat(items)
                    .extracting(VacancySummary::role)
                    .containsExactly(
                            "Closed last, Software Engineer",
                            "Closed between, Software Engineer",
                            "Closed first, Software Engineer");
        }
    }
}
