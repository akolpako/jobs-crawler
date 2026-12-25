package io.github.akolpako.jobscrawler.application.port.out.vacancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.application.fake.StoredVacancies;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.config.StoredTitle;
import io.github.akolpako.jobscrawler.domain.config.TitleOutcome;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.fixture.CvCheckFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FilterResultFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.CardAdvice;
import io.github.akolpako.jobscrawler.domain.vacancy.CardMark;
import io.github.akolpako.jobscrawler.domain.vacancy.ClosedReason;
import io.github.akolpako.jobscrawler.domain.vacancy.CvCheck;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import io.github.akolpako.jobscrawler.domain.vacancy.Lease;
import io.github.akolpako.jobscrawler.domain.vacancy.Preparation;
import io.github.akolpako.jobscrawler.domain.vacancy.SourceRef;
import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancySnapshot;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

public abstract class VacancyRepositoryContract {

    private static final Instant NOW = Instant.parse("2026-11-14T08:00:00Z");
    private static final Instant LATER = Instant.parse("2026-11-14T08:05:00Z");
    private static final TitleRules RULES = VacancyCardFixture.RULES;
    private static final String UNKNOWN_ID = "0123456789abcdef01234567";
    private static final String LOGO = "https://media.jobs.ch/images/logo-1";
    private static final String OTHER_LOGO = "https://media.jobs.ch/images/logo-2";

    protected abstract VacancyRepository repository();

    /** The same store read as traces. */
    protected abstract VacancyTraces traces();

    private static Vacancy discovered(VacancyCard card) {
        return Vacancy.discover(card, RULES, "company-1", NOW);
    }

    private static Vacancy discovered(String source, String externalId) {
        return discovered(VacancyCardFixture.create()
                .withSource(source)
                .withExternalId(externalId)
                .build());
    }

    private static Vacancy withExtraSource(Vacancy vacancy, SourceRef extra) {
        List<SourceRef> sources = new ArrayList<>(vacancy.sources());
        sources.add(extra);
        return Vacancy.restore(new VacancySnapshot(
                vacancy.id(),
                vacancy.companyId(),
                vacancy.company(),
                vacancy.role(),
                vacancy.city(),
                sources,
                vacancy.text(),
                vacancy.attrs(),
                vacancy.state(),
                vacancy.evaluation(),
                vacancy.history(),
                vacancy.decisions(),
                vacancy.lease(),
                vacancy.translation(),
                vacancy.launchId(),
                vacancy.duplicateOf(),
                vacancy.placeIds(),
                vacancy.watched(),
                vacancy.version()));
    }

    @Test
    void insert_newVacancy_assignsId() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));

        assertThat(stored.id()).isNotBlank();
    }

    @Test
    void insert_newVacancy_isFoundWithAllFields() {
        Vacancy stored =
                repository().insert(discovered(VacancyCardFixture.create().build()));

        assertThat(repository().findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .hasSameStateAs(stored);
    }

    @Test
    void update_watched_isFoundWatched() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));

        repository()
                .update(VacancyFixture.create()
                        .withId(stored.id())
                        .withExternalId("a1")
                        .rated(Band.GREEN, 1)
                        .watched()
                        .build());

        assertThat(repository().findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .isWatched();
    }

    @Test
    void insert_sameSourceAndExternalId_isRejected() {
        repository().insert(discovered("jobsch", "a1"));

        assertThatThrownBy(() -> repository().insert(discovered("jobsch", "a1")))
                .isInstanceOf(DuplicateVacancyException.class)
                .hasMessageContaining("jobsch:a1");
    }

    @Test
    void insert_sameExternalIdOnOtherSource_isStored() {
        repository().insert(discovered("jobsch", "a1"));

        repository().insert(discovered("linkedin", "a1"));

        assertThat(repository().findKnownExternalIds("linkedin", List.of("a1"))).containsExactly("a1");
    }

    @Test
    void insert_alreadyStored_throws() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));

        assertThatThrownBy(() -> repository().insert(stored)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void insert_storedVacancyHasSourcesFromOtherPairs_isStored() {
        Vacancy merged = repository().insert(discovered("jobsch", "a1"));
        repository()
                .update(withExtraSource(
                        merged, new SourceRef("linkedin", "b2", "https://www.linkedin.com/jobs/view/b2/", null, NOW)));

        repository().insert(discovered("jobsch", "b2"));

        assertThat(repository().findKnownExternalIds("jobsch", List.of("b2"))).containsExactly("b2");
    }

    @Test
    void update_attachedText_isStored() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));
        stored.attachText("We build payment systems in Java.", Attrs.NONE, LATER);

        repository().update(stored);

        assertThat(repository().findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .hasStatus(VacancyStatus.FETCHED)
                .hasText("We build payment systems in Java.");
    }

    @Test
    void update_rejectedAfterRating_isFoundUnchanged() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));
        Vacancy rejected = VacancyFixture.create()
                .withId(stored.id())
                .withExternalId("a1")
                .decided(VacancyStatus.REJECTED)
                .withRejectReason("minus_2", "Consulting")
                .build();

        Vacancy saved = repository().update(rejected);

        assertThat(repository().findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .hasSameStateAs(saved);
    }

    @Test
    void update_filteredWithQuote_isFoundUnchanged() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));
        Vacancy filtered = VacancyFixture.create()
                .withId(stored.id())
                .withExternalId("a1")
                .filteredBy("language", "German C1 required", 3)
                .build();

        Vacancy saved = repository().update(filtered);

        assertThat(repository().findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .hasSameStateAs(saved);
    }

    @Test
    void update_marksAndSystemFlags_areFoundUnchanged() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));
        Vacancy marked = VacancyFixture.create()
                .withId(stored.id())
                .withExternalId("a1")
                .passed(3)
                .withMarks(Mark.of("office"), Mark.other("Start date unclear"))
                .build();

        Vacancy saved = repository().update(marked);

        assertThat(repository().findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .evaluation()
                .hasMarks(Mark.of("office"), Mark.other("Start date unclear"));
        assertThat(repository().findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .hasSameStateAs(saved);
    }

    @Test
    void update_withDecisions_isFoundUnchanged() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));
        Vacancy noted = VacancyFixture.create()
                .withId(stored.id())
                .withExternalId("a1")
                .rated(Band.GREEN, 3)
                .build();
        noted.addDecision("Ask about the team", Instant.parse("2026-11-15T08:00:00Z"));

        Vacancy saved = repository().update(noted);

        assertThat(repository().findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .hasSameStateAs(saved);
    }

    @Test
    void update_leased_storesLease() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));
        stored.attachText("We build payment systems in Java.", Attrs.NONE, LATER);
        stored.lease(new Lease("batch-1", VacancyStatus.FETCHED, 3, LATER));

        Vacancy saved = repository().update(stored);

        assertThat(repository().findById(stored.id()))
                .get()
                .extracting(Vacancy::lease)
                .isEqualTo(new Lease("batch-1", VacancyStatus.FETCHED, 3, LATER))
                .isEqualTo(saved.lease());
    }

    @Test
    void insert_titleRejected_isFoundWithItsWord() {
        Vacancy stored = repository()
                .insert(discovered(
                        VacancyCardFixture.create().withRole("Junior Engineer").build()));

        assertThat(repository().findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .isTitleRejectedFor("junior");
    }

    @Test
    void update_inPreparation_isFoundUnchanged() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));
        Vacancy preparing = VacancyFixture.create()
                .withId(stored.id())
                .withExternalId("a1")
                .decided(VacancyStatus.PREPARING)
                .withPreparation(new Preparation(
                        LATER,
                        "/notes/Example.md",
                        List.of(
                                new FileRef(FileRef.Kind.CV, "/notes/cv.pdf"),
                                new FileRef(FileRef.Kind.LETTER, "/notes/letter.pdf"))))
                .build();

        Vacancy saved = repository().update(preparing);

        assertThat(repository().findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .hasSameStateAs(saved);
    }

    @Test
    void update_preparedWithParsedCvCheck_isFoundUnchanged() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));
        Vacancy prepared = VacancyFixture.create()
                .withId(stored.id())
                .withExternalId("a1")
                .decided(VacancyStatus.PREPARED)
                .withCvCheck(CvCheckFixture.parsed()
                        .withExtractability(CvCheck.Extractability.PARTIAL)
                        .build())
                .build();

        Vacancy saved = repository().update(prepared);

        assertThat(repository().findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .hasSameStateAs(saved)
                .hasCvCheck(CvCheckFixture.parsed()
                        .withExtractability(CvCheck.Extractability.PARTIAL)
                        .build());
    }

    @Test
    void update_preparingWithWordsOnlyCvCheck_isFoundUnchanged() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));
        Vacancy preparing = VacancyFixture.create()
                .withId(stored.id())
                .withExternalId("a1")
                .decided(VacancyStatus.PREPARING)
                .withCvCheck(CvCheckFixture.wordsOnly().build())
                .build();

        Vacancy saved = repository().update(preparing);

        assertThat(repository().findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .hasSameStateAs(saved)
                .hasCvCheck(CvCheckFixture.wordsOnly().build());
    }

    @Test
    void update_translated_isFoundUnchanged() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));
        Vacancy translated = VacancyFixture.create()
                .withId(stored.id())
                .withExternalId("a1")
                .rated(Band.GREEN, 1)
                .withTranslation(new Translation("de", MainLanguage.EN, "We build payment systems.", LATER))
                .build();

        Vacancy saved = repository().update(translated);

        assertThat(repository().findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .hasTranslation(saved.translation());
    }

    @Test
    void update_textInEnglish_keepsEnglishMarkWithoutText() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));
        Vacancy english = VacancyFixture.create()
                .withId(stored.id())
                .withExternalId("a1")
                .rated(Band.GREEN, 1)
                .withTranslation(new Translation("en", MainLanguage.EN, null, LATER))
                .build();

        repository().update(english);

        assertThat(repository().findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .hasTranslation(new Translation("en", MainLanguage.EN, null, LATER));
    }

    @Test
    void findAllTraces_everyStatus_returnsEachWithoutText() {
        Vacancy discovered = repository().insert(discovered("jobsch", "a1"));
        Vacancy filtered = repository().insert(discovered("jobsch", "a2"));
        Vacancy rated = repository().insert(discovered("jobsch", "a3"));
        repository()
                .update(VacancyFixture.create()
                        .withId(filtered.id())
                        .withExternalId("a2")
                        .filteredBy("language", "German C1 required", 3)
                        .build());
        repository()
                .update(VacancyFixture.create()
                        .withId(rated.id())
                        .withExternalId("a3")
                        .withLegacyRejectReason("consulting")
                        .decided(VacancyStatus.REJECTED)
                        .build());

        List<VacancyTrace> found = traces().findAllTraces();

        assertThat(found)
                .extracting(
                        VacancyTrace::id,
                        VacancyTrace::status,
                        VacancyTrace::rules,
                        VacancyTrace::group,
                        VacancyTrace::rejectReason)
                .containsExactlyInAnyOrder(
                        tuple(discovered.id(), VacancyStatus.DISCOVERED, List.of(), null, null),
                        tuple(filtered.id(), VacancyStatus.FILTERED, List.of("language"), null, null),
                        tuple(rated.id(), VacancyStatus.REJECTED, List.of(), "yellow", "consulting"));
        assertThat(found).allSatisfy(trace -> assertThat(trace.history()).isNotEmpty());
    }

    @Test
    void findAllTraces_linkedVacancy_carriesItsLink() {
        Vacancy earlier = repository().insert(discovered("jobsch", "a1"));
        DuplicateLink link = new DuplicateLink(earlier.id(), 0.74, DuplicateLink.Kind.DOUBTFUL);
        Vacancy later = repository().insert(discovered("linkedin", "b1"));
        repository()
                .update(VacancyFixture.create()
                        .withId(later.id())
                        .withSource("linkedin")
                        .withExternalId("b1")
                        .fetched()
                        .withDuplicateOf(link)
                        .build());

        List<VacancyTrace> found = traces().findAllTraces();

        assertThat(found).extracting(VacancyTrace::duplicateOf).containsExactlyInAnyOrder(null, link);
    }

    @Test
    void findAllTraces_vacancyWithEveryTracedField_readsItAsTheDomainDoes() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));
        repository()
                .update(VacancyFixture.create()
                        .withId(stored.id())
                        .withExternalId("a1")
                        .rated(Band.GREEN, 1)
                        .watched()
                        .withMarks(new Mark(Criteria.OTHER, "Relocation offered"))
                        .withEvaluatedAt(LATER)
                        .withDuplicateOf(new DuplicateLink(UNKNOWN_ID, 0.74, DuplicateLink.Kind.DOUBTFUL))
                        .withLease(new Lease("batch-1", VacancyStatus.FETCHED, 1, LATER))
                        .build());
        VacancyTrace expected =
                VacancyTrace.of(repository().findById(stored.id()).orElseThrow());

        List<VacancyTrace> found = traces().findAllTraces();

        assertThat(found).containsExactly(expected);
    }

    @Test
    void findTraces_someStatuses_returnsOnlyVacanciesInThem() {
        Vacancy fetched = repository().insert(discovered("jobsch", "a1"));
        repository().insert(discovered("jobsch", "a2"));
        Vacancy rejected = repository().insert(discovered("jobsch", "a3"));
        repository()
                .update(VacancyFixture.create()
                        .withId(fetched.id())
                        .withExternalId("a1")
                        .fetched()
                        .build());
        repository()
                .update(VacancyFixture.create()
                        .withId(rejected.id())
                        .withExternalId("a3")
                        .decided(VacancyStatus.REJECTED)
                        .withRejectReason("minus_1", "Consulting")
                        .build());

        List<VacancyTrace> found = traces().findTraces(Set.of(VacancyStatus.FETCHED, VacancyStatus.REJECTED));

        assertThat(found)
                .extracting(VacancyTrace::id, VacancyTrace::status)
                .containsExactlyInAnyOrder(
                        tuple(fetched.id(), VacancyStatus.FETCHED), tuple(rejected.id(), VacancyStatus.REJECTED));
    }

    @Test
    void countEachStatus_storedVacancies_countsThoseOfEachStatus() {
        repository().insert(discovered("jobsch", "a1"));
        repository().insert(discovered("jobsch", "a2"));
        Vacancy fetched = repository().insert(discovered("jobsch", "a3"));
        repository()
                .update(VacancyFixture.create()
                        .withId(fetched.id())
                        .withExternalId("a3")
                        .fetched()
                        .build());

        Map<VacancyStatus, Integer> counts = traces().countEachStatus();

        assertThat(counts)
                .containsExactlyInAnyOrderEntriesOf(Map.of(VacancyStatus.DISCOVERED, 2, VacancyStatus.FETCHED, 1));
    }

    @Test
    void countFilteredByRules_filteredVacancies_countsEachListOfRules() {
        Vacancy language = repository().insert(discovered("jobsch", "a1"));
        Vacancy secondLanguage = repository().insert(discovered("jobsch", "a2"));
        Vacancy blocked = repository().insert(discovered("jobsch", "a3"));
        repository().insert(discovered("jobsch", "a4"));
        repository()
                .update(VacancyFixture.create()
                        .withId(language.id())
                        .withExternalId("a1")
                        .filteredBy("language", "German C1", 1)
                        .build());
        repository()
                .update(VacancyFixture.create()
                        .withId(secondLanguage.id())
                        .withExternalId("a2")
                        .filteredBy("language", "German C2", 1)
                        .build());
        repository()
                .update(VacancyFixture.create()
                        .withId(blocked.id())
                        .withExternalId("a3")
                        .companyBlocked()
                        .build());

        Map<List<String>, Integer> counts = traces().countFilteredByRules();

        assertThat(counts)
                .containsExactlyInAnyOrderEntriesOf(Map.of(List.of("language"), 2, List.of("company_blocked"), 1));
    }

    @Test
    void countFilteredByRules_rejectedByCard_countsItUnderItsRules() {
        stored(VacancyFixture.create().filteredByCard("level", "Senior", 1));
        stored(VacancyFixture.create().filteredBy("language", "German C1", 1));

        Map<List<String>, Integer> counts = traces().countFilteredByRules();

        assertThat(counts).containsExactlyInAnyOrderEntriesOf(Map.of(List.of("level"), 1, List.of("language"), 1));
    }

    @Test
    void findStoredIds_someIdsUnknown_returnsTheStoredOnes() {
        Vacancy first = repository().insert(discovered("jobsch", "a1"));
        Vacancy second = repository().insert(discovered("jobsch", "a2"));

        Set<String> stored = traces().findStoredIds(List.of(first.id(), second.id(), UNKNOWN_ID));

        assertThat(stored).containsExactlyInAnyOrder(first.id(), second.id());
    }

    @Test
    void insert_newVacancy_startsAtVersionZero() {
        assertThat(repository().insert(discovered("jobsch", "a1")).version()).isZero();
    }

    @Test
    void update_storedVersion_returnsNextVersion() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));
        stored.attachText("Java.", Attrs.NONE, LATER);

        Vacancy saved = repository().update(stored);

        assertThat(saved.version()).isEqualTo(1L);
        assertThat(repository().findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .hasVersion(1L);
    }

    @Test
    void update_staleVersion_throwsConcurrentUpdate() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));
        Vacancy other = repository().findById(stored.id()).orElseThrow();
        other.attachText("Java.", Attrs.NONE, LATER);
        repository().update(other);

        assertThatThrownBy(() -> repository().update(stored)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void update_afterMarkSeen_throwsConcurrentUpdate() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));
        repository().markSeen("jobsch", List.of("a1"), LATER);
        stored.attachText("Java.", Attrs.NONE, LATER);

        assertThatThrownBy(() -> repository().update(stored)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void update_unknownId_throwsConcurrentUpdate() {
        Vacancy unknown = VacancyFixture.create().withId(UNKNOWN_ID).build();

        assertThatThrownBy(() -> repository().update(unknown)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void update_withoutVersion_throws() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));
        Vacancy unversioned = VacancyFixture.create()
                .withIdAndSource(stored.id())
                .withVersion(null)
                .build();

        assertThatThrownBy(() -> repository().update(unversioned)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void findByLeaseBatchId_leasedAndOthers_returnsBatchOnly() {
        Vacancy first = repository().insert(discovered("jobsch", "a1"));
        Vacancy second = repository().insert(discovered("jobsch", "a2"));
        repository().insert(discovered("jobsch", "a3"));
        first.attachText("Java.", Attrs.NONE, LATER);
        first.lease(new Lease("batch-1", VacancyStatus.FETCHED, 1, LATER));
        repository().update(first);
        second.attachText("Java.", Attrs.NONE, LATER);
        second.lease(new Lease("batch-2", VacancyStatus.FETCHED, 1, LATER));
        repository().update(second);

        assertThat(repository().findByLeaseBatchId("batch-1"))
                .extracting(Vacancy::id)
                .containsExactly(first.id());
    }

    @Test
    void findWithoutCompany_mixed_returnsNamedEmployersWithoutCompany() {
        Vacancy unlinked = repository()
                .insert(Vacancy.discover(
                        VacancyCardFixture.create().withExternalId("a1").build(), RULES, null, NOW));
        repository().insert(discovered("jobsch", "a2"));
        repository()
                .insert(Vacancy.discover(
                        VacancyCardFixture.create()
                                .withExternalId("a3")
                                .withoutCompany()
                                .build(),
                        RULES,
                        null,
                        NOW));

        assertThat(repository().findWithoutCompany()).extracting(Vacancy::id).containsExactly(unlinked.id());
    }

    @Test
    void findById_unknownId_isEmpty() {
        assertThat(repository().findById(UNKNOWN_ID)).isEmpty();
    }

    @Test
    void findByStatus_mixedStatuses_returnsOnlyThatStatus() {
        repository().insert(discovered("jobsch", "a1"));
        repository()
                .insert(discovered(VacancyCardFixture.create()
                        .withExternalId("a2")
                        .withRole("Junior Engineer")
                        .build()));

        List<Vacancy> found = repository().findByStatus(VacancyStatus.TITLE_REJECTED);

        assertThat(found).extracting(Vacancy::role).containsExactly("Junior Engineer");
    }

    @Test
    void findKnownExternalIds_someStored_returnsStoredOfThatSource() {
        repository().insert(discovered("jobsch", "a1"));
        repository().insert(discovered("linkedin", "a2"));

        assertThat(repository().findKnownExternalIds("jobsch", List.of("a1", "a2", "a3")))
                .containsExactly("a1");
    }

    private Vacancy storedIn(String externalId, String city) {
        return repository()
                .insert(discovered(VacancyCardFixture.create()
                        .withExternalId(externalId)
                        .withCity(city)
                        .build()));
    }

    @Test
    void locate_vacanciesOfTheKey_getThePlaces() {
        Vacancy zurich = storedIn("a1", "Zürich");
        Vacancy alsoZurich = storedIn("a2", "8005 Zurich");
        Vacancy bern = storedIn("a3", "Bern");

        repository().locate("zurich", List.of("p1"));

        assertThat(repository().findById(zurich.id()))
                .get(VacancyAssert.VACANCY)
                .hasPlaces("p1");
        assertThat(repository().findById(alsoZurich.id()))
                .get(VacancyAssert.VACANCY)
                .hasPlaces("p1");
        assertThat(repository().findById(bern.id())).get(VacancyAssert.VACANCY).hasPlaces();
    }

    @Test
    void clearPlaces_vacanciesOfTheKeys_loseTheirPlaces() {
        Vacancy zurich = storedIn("a1", "Zürich");
        Vacancy zug = storedIn("a2", "Zug");
        Vacancy bern = storedIn("a3", "Bern");
        repository().locate("zurich", List.of("p1"));
        repository().locate("zug", List.of("p1"));
        repository().locate("bern", List.of("p1"));

        repository().clearPlaces(List.of("zurich", "zug"));

        assertThat(repository().findById(zurich.id()))
                .get(VacancyAssert.VACANCY)
                .hasPlaces();
        assertThat(repository().findById(zug.id())).get(VacancyAssert.VACANCY).hasPlaces();
        assertThat(repository().findById(bern.id())).get(VacancyAssert.VACANCY).hasPlaces("p1");
    }

    @Test
    void clearPlaces_vacancyReadBefore_cannotBeWrittenOver() {
        Vacancy stored = storedIn("a1", "Zug");
        repository().clearPlaces(List.of("zug"));
        stored.attachText("Java.", Attrs.NONE, LATER);

        assertThatThrownBy(() -> repository().update(stored)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void locate_vacancyReadBefore_cannotBeWrittenOver() {
        Vacancy stored = storedIn("a1", "Zug");
        repository().locate("zug", List.of("p1"));
        stored.attachText("Java.", Attrs.NONE, LATER);

        assertThatThrownBy(() -> repository().update(stored)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void countBySource_vacanciesInSeveralStatuses_countsThoseOfTheStatusPerSource() {
        repository().insert(discovered("jobsch", "a1"));
        Vacancy onBoth = repository().insert(discovered("jobsch", "a2"));
        repository()
                .update(withExtraSource(
                        withExtraSource(
                                onBoth,
                                new SourceRef(
                                        "jobsch", "a3", "https://www.jobs.ch/en/vacancies/detail/a3/", null, NOW)),
                        new SourceRef("linkedin", "l1", "https://www.linkedin.com/jobs/view/l1/", null, NOW)));
        Vacancy fetched = repository().insert(discovered("jobsch", "a4"));
        fetched.attachText("Java.", Attrs.NONE, LATER);
        repository().update(fetched);

        assertThat(repository().countBySource(VacancyStatus.DISCOVERED))
                .containsOnly(entry("jobsch", 2L), entry("linkedin", 1L));
    }

    @Test
    void countByPlace_vacanciesInSeveralPlaces_countsEachPlace() {
        storedIn("a1", "Zug");
        storedIn("a2", "Zug, Baar");
        repository().locate("zug", List.of("p1"));
        repository().locate("zug baar", List.of("p1", "p2"));

        assertThat(repository().countByPlace()).containsOnly(entry("p1", 2L), entry("p2", 1L));
    }

    @Test
    void countByPlaceKeys_givenKeys_countsTheirVacancies() {
        storedIn("a1", "Zug");
        storedIn("a2", "ZUG");
        storedIn("a3", "Bern");

        assertThat(repository().countByPlaceKeys(List.of("zug", "cham"))).containsOnly(entry("zug", 2L));
    }

    @Test
    void findLatestByPlaceKey_twoVacancies_findsTheLaterStored() {
        storedIn("a1", "Zug");
        Vacancy later = storedIn("a2", "Zug");

        assertThat(repository().findLatestByPlaceKey("zug"))
                .get()
                .extracting(Vacancy::id)
                .isEqualTo(later.id());
    }

    @Test
    void countComparedByPlaceKeys_titleRejectedAndBlocked_areLeftOut() {
        storedIn("a1", "Zug");
        stored(VacancyFixture.create().withIdAndSource("a2").withCity("Zug").titleRejected("junior"));
        stored(VacancyFixture.create().withIdAndSource("a3").withCity("Zug").companyBlocked());
        stored(VacancyFixture.create()
                .withIdAndSource("a4")
                .withCity("Cham")
                .filteredBy(
                        List.of(
                                FilterResultFixture.rule("employment", "Befristet"),
                                FilterResultFixture.rule("language", "Fliessend Deutsch")),
                        1));

        assertThat(repository().countComparedByPlaceKeys(List.of("zug", "cham")))
                .containsOnly(entry("zug", 1L), entry("cham", 1L));
    }

    @Test
    void findLatestComparedByPlaceKey_laterTitleRejected_findsTheLatestCompared() {
        Vacancy compared = storedIn("a1", "Zug");
        stored(VacancyFixture.create().withIdAndSource("a2").withCity("Zug").titleRejected("junior"));

        assertThat(repository().findLatestComparedByPlaceKey("zug"))
                .get()
                .extracting(Vacancy::id)
                .isEqualTo(compared.id());
    }

    @Test
    void findCities_vacanciesWithAndWithoutCity_listsEachCityOnce() {
        storedIn("a1", "Zug");
        storedIn("a2", "Zug");
        repository()
                .insert(discovered(VacancyCardFixture.create()
                        .withExternalId("a3")
                        .withoutCity()
                        .build()));

        assertThat(repository().findCities()).containsExactly("Zug");
    }

    @Test
    void markSeen_storedRef_setsLastSeenAt() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));

        repository().markSeen("jobsch", List.of("a1"), LATER);

        assertThat(repository().findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .firstSource()
                .wasLastSeenAt(LATER);
    }

    @Test
    void markSeen_sameExternalIdOnOtherSource_keepsItsLastSeenAt() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));
        repository()
                .update(withExtraSource(
                        stored, new SourceRef("linkedin", "a1", "https://www.linkedin.com/jobs/view/a1/", null, NOW)));

        repository().markSeen("jobsch", List.of("a1"), LATER);

        assertThat(repository().findById(stored.id()))
                .get()
                .extracting(vacancy ->
                        vacancy.sources().stream().map(SourceRef::lastSeenAt).toList())
                .isEqualTo(List.of(LATER, NOW));
    }

    @Test
    void markSeen_otherVacancy_keepsItsLastSeenAt() {
        repository().insert(discovered("jobsch", "a1"));
        Vacancy other = repository().insert(discovered("jobsch", "a2"));

        repository().markSeen("jobsch", List.of("a1", "unknown"), LATER);

        assertThat(repository().findById(other.id()))
                .get(VacancyAssert.VACANCY)
                .firstSource()
                .wasLastSeenAt(NOW);
    }

    @Test
    void addLogoLinks_postingWithoutLogo_takesIt() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));

        repository().addLogoLinks("jobsch", Map.of("a1", LOGO));

        assertThat(repository().findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .firstSource()
                .hasLogo(LOGO);
    }

    @Test
    void addLogoLinks_postingWithLogo_keepsIt() {
        Vacancy stored = repository()
                .insert(discovered(VacancyCardFixture.create()
                        .withExternalId("a1")
                        .withLogoUrl(LOGO)
                        .build()));

        repository().addLogoLinks("jobsch", Map.of("a1", OTHER_LOGO));

        assertThat(repository().findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .firstSource()
                .hasLogo(LOGO);
    }

    @Test
    void addLogoLinks_changedPosting_raisesItsVersion() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));
        repository().addLogoLinks("jobsch", Map.of("a1", LOGO));
        stored.attachText("Java.", Attrs.NONE, LATER);

        assertThatThrownBy(() -> repository().update(stored)).isInstanceOf(ConcurrentUpdateException.class);
    }

    private Vacancy titled(String role) {
        return repository()
                .insert(discovered(VacancyCardFixture.create()
                        .withSource("swissdevjobs")
                        .withExternalId("a1")
                        .withRole(role)
                        .build()));
    }

    private String roleOf(Vacancy vacancy) {
        return repository()
                .findById(Objects.requireNonNull(vacancy.id()))
                .orElseThrow()
                .role();
    }

    @Test
    void shortenRoles_titleWithAnEnding_takesTheShorterOne() {
        Vacancy stored = titled("Software Engineer - Solothurn");

        repository().shortenRoles("swissdevjobs", Map.of("a1", "Software Engineer"));

        assertThat(roleOf(stored)).isEqualTo("Software Engineer");
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "Software Engineer Solothurn | Software Engineer",
                "Software Engineer - Solothurn | Software Engineer (a)",
                "Software Engineer | Engineer",
                "Software Engineer - Solothurn | Software Engineer - Bern"
            })
    void shortenRoles_titleNotTheGivenOneWithAnEnding_keepsIt(String storedRole, String role) {
        Vacancy stored = titled(storedRole);

        repository().shortenRoles("swissdevjobs", Map.of("a1", role));

        assertThat(roleOf(stored)).isEqualTo(storedRole);
    }

    @Test
    void shortenRoles_laterPostingOfTheVacancy_keepsTheTitle() {
        Vacancy stored = repository()
                .insert(discovered(VacancyCardFixture.create()
                        .withExternalId("a1")
                        .withRole("Software Engineer - Solothurn")
                        .build()));
        repository()
                .update(withExtraSource(
                        stored, new SourceRef("swissdevjobs", "b1", "https://swissdevjobs.ch/jobs/b1", null, NOW)));

        repository().shortenRoles("swissdevjobs", Map.of("b1", "Software Engineer"));

        assertThat(roleOf(stored)).isEqualTo("Software Engineer - Solothurn");
    }

    @Test
    void shortenRoles_changedVacancy_raisesItsVersion() {
        Vacancy stored = titled("Software Engineer - Solothurn");
        repository().shortenRoles("swissdevjobs", Map.of("a1", "Software Engineer"));
        stored.attachText("Java.", Attrs.NONE, LATER);

        assertThatThrownBy(() -> repository().update(stored)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void findLogoLinks_companiesWithAndWithoutLogos_givesTheLogoSeenLast() {
        repository()
                .insert(Vacancy.discover(
                        VacancyCardFixture.create()
                                .withExternalId("a1")
                                .withLogoUrl(OTHER_LOGO)
                                .build(),
                        RULES,
                        "company-1",
                        NOW));
        repository()
                .insert(Vacancy.discover(
                        VacancyCardFixture.create()
                                .withExternalId("a2")
                                .withLogoUrl(LOGO)
                                .build(),
                        RULES,
                        "company-1",
                        LATER));
        repository()
                .insert(Vacancy.discover(
                        VacancyCardFixture.create().withExternalId("a3").build(), RULES, "company-2", NOW));
        repository()
                .insert(Vacancy.discover(
                        VacancyCardFixture.create()
                                .withExternalId("a4")
                                .withLogoUrl(LOGO)
                                .build(),
                        RULES,
                        "company-3",
                        NOW));

        assertThat(repository().findLogoLinks(List.of("company-1", "company-2")))
                .containsExactly(entry("company-1", LOGO));
    }

    @Test
    void findCompaniesWithText_companiesWithAndWithoutText_givesTheAskedOnesWithAText() {
        storedWithText("a1", "company-1", NOW);
        repository().insert(companyCard("a2", "company-2"));
        storedWithText("a3", "company-3", NOW);

        assertThat(repository().findCompaniesWithText(List.of("company-1", "company-2")))
                .containsExactly("company-1");
    }

    @Test
    void findCompaniesWithText_vacancyFilteredAfterItsText_givesItsCompany() {
        Vacancy stored = storedWithText("a1", "company-1", NOW);
        stored.filterOutBlocked(LATER);
        repository().update(stored);

        assertThat(repository().findCompaniesWithText(List.of("company-1"))).containsExactly("company-1");
    }

    @Test
    void findCompaniesWithText_severalTexts_putsTheCompanyOfTheLatestTextFirst() {
        storedWithText("a1", "company-1", NOW);
        storedWithText("a2", "company-2", LATER);
        storedWithText("a3", "company-1", LATER.plusSeconds(60));

        assertThat(repository().findCompaniesWithText(List.of("company-1", "company-2")))
                .containsExactly("company-1", "company-2");
    }

    @Test
    void findCompaniesWithText_vacancyFetchedAgain_keepsTheTimeItsTextWasTaken() {
        Vacancy sentBack = storedWithText("a1", "company-1", NOW);
        storedWithText("a2", "company-2", LATER);
        sentBack.filterOutBlocked(LATER.plusSeconds(60));
        sentBack.unblock(LATER.plusSeconds(120));
        repository().update(sentBack);

        assertThat(repository().findCompaniesWithText(List.of("company-1", "company-2")))
                .containsExactly("company-2", "company-1");
    }

    @Test
    void findCompaniesWithText_noCompanies_givesNone() {
        storedWithText("a1", "company-1", NOW);

        assertThat(repository().findCompaniesWithText(List.of())).isEmpty();
    }

    private static Vacancy companyCard(String externalId, String companyId) {
        return Vacancy.discover(
                VacancyCardFixture.create().withExternalId(externalId).build(), RULES, companyId, NOW);
    }

    private Vacancy storedWithText(String externalId, String companyId, Instant takenAt) {
        Vacancy stored = repository().insert(companyCard(externalId, companyId));
        stored.attachText("Java.", Attrs.NONE, takenAt);
        return repository().update(stored);
    }

    private Vacancy storedOnTwoSites() {
        Vacancy stored = repository().insert(discovered("jobsch", "a1"));
        return repository()
                .update(withExtraSource(
                        stored,
                        new SourceRef(
                                "linkedin",
                                "4000000101",
                                "https://www.linkedin.com/jobs/view/4000000101/",
                                null,
                                NOW)));
    }

    private Vacancy linkedTo(String externalId, String vacancyId, DuplicateLink.Kind kind) {
        Vacancy vacancy = repository().insert(discovered("linkedin", externalId));
        vacancy.linkDuplicate(new DuplicateLink(vacancyId, 0.74, kind));
        return repository().update(vacancy);
    }

    @Test
    void update_takenDownOnOneSite_isFoundWithTheTime() {
        Vacancy vacancy = storedOnTwoSites();
        vacancy.takePostingDown("jobsch", LATER);

        repository().update(vacancy);

        assertThat(repository().findById(vacancy.id()))
                .get(VacancyAssert.VACANCY)
                .hasStatus(VacancyStatus.DISCOVERED)
                .hasTakenDownPostings("jobsch:a1");
    }

    @Test
    void markSeen_takenDownRef_isNotTakenDownAnyMore() {
        Vacancy vacancy = storedOnTwoSites();
        vacancy.takePostingDown("jobsch", LATER);
        repository().update(vacancy);

        repository().markSeen("jobsch", List.of("a1"), LATER);

        assertThat(repository().findById(vacancy.id()))
                .get(VacancyAssert.VACANCY)
                .hasTakenDownPostings();
    }

    @Test
    void update_linkedDuplicate_isFoundUnchanged() {
        Vacancy original = repository().insert(discovered("jobsch", "a1"));

        Vacancy linked = linkedTo("4000000101", original.id(), DuplicateLink.Kind.DOUBTFUL);

        assertThat(repository().findById(linked.id()))
                .get(VacancyAssert.VACANCY)
                .hasSameStateAs(linked);
    }

    @Test
    void update_merged_isFoundWithItsPrimary() {
        String primary = stored(VacancyFixture.create().rated(Band.GREEN, 1));
        Vacancy merged =
                StoredVacancies.store(repository(), VacancyFixture.create().merged(primary));

        assertThat(repository().findById(merged.id()))
                .get(VacancyAssert.VACANCY)
                .isMergedInto(primary);
    }

    @Test
    void findByCompanyId_mixed_returnsThatCompanysVacancies() {
        Vacancy ours = repository().insert(discovered("jobsch", "a1"));
        repository()
                .insert(Vacancy.discover(
                        VacancyCardFixture.create().withExternalId("a2").build(), RULES, "company-2", NOW));
        repository()
                .insert(Vacancy.discover(
                        VacancyCardFixture.create().withExternalId("a3").build(), RULES, null, NOW));

        List<Vacancy> found = repository().findByCompanyId("company-1");

        assertThat(found).extracting(Vacancy::id).containsExactly(ours.id());
    }

    @Test
    void findMergedInto_mixed_returnsVacanciesMergedIntoIt() {
        String primary = stored(VacancyFixture.create().rated(Band.GREEN, 1));
        String other = stored(VacancyFixture.create().rated(Band.YELLOW, 1));
        String merged = stored(VacancyFixture.create().merged(primary));
        stored(VacancyFixture.create().merged(other));

        List<Vacancy> found = repository().findMergedInto(primary);

        assertThat(found).extracting(Vacancy::id).containsExactly(merged);
    }

    @Test
    void findDuplicates_mixedKinds_returnsThatKind() {
        Vacancy original = repository().insert(discovered("jobsch", "a1"));
        Vacancy doubtful = linkedTo("4000000101", original.id(), DuplicateLink.Kind.DOUBTFUL);
        linkedTo("4000000103", original.id(), DuplicateLink.Kind.REPOSTED);

        List<Vacancy> found = repository().findDuplicates(DuplicateLink.Kind.DOUBTFUL);

        assertThat(found).extracting(Vacancy::id).containsExactly(doubtful.id());
    }

    private static Stream<CardMark> cardMarks() {
        return Stream.of(
                new CardMark.Judged(CardAdvice.DOWNLOAD, 2, LATER),
                new CardMark.Judged(CardAdvice.LATER, 2, LATER),
                new CardMark.UserReturned(LATER));
    }

    @ParameterizedTest
    @MethodSource("cardMarks")
    void update_judgedCard_isFoundWithItsMark(CardMark mark) {
        String id = stored(VacancyFixture.create().withCardMark(mark));

        assertThat(repository().findById(id)).get(VacancyAssert.VACANCY).hasCardMark(mark);
    }

    @Test
    void update_filteredByCard_isFoundWithoutText() {
        String id = stored(VacancyFixture.create().filteredByCard("role", "Software Engineer", 1));

        assertThat(repository().findById(id))
                .get(VacancyAssert.VACANCY)
                .isFilteredByCard(new RuleBreach("role", "Software Engineer"));
    }

    @Test
    void countFilteredByCard_amongOtherFiltered_countsCardRejectsOnly() {
        stored(VacancyFixture.create().filteredByCard("role", "Software Engineer", 1));
        stored(VacancyFixture.create().filteredByCard("level", "Senior", 1));
        stored(VacancyFixture.create().filteredBy("language", "German C1", 1));
        stored(VacancyFixture.create().companyBlocked());
        stored(VacancyFixture.create().discovered());

        int counted = traces().countFilteredByCard();

        assertThat(counted).isEqualTo(2);
    }

    @Test
    void update_closedUnseen_isFoundWithItsReason() {
        String id = stored(VacancyFixture.create().closedUnseen());

        assertThat(repository().findById(id)).get(VacancyAssert.VACANCY).isClosedFor(ClosedReason.UNSEEN);
    }

    @Test
    void findAllTraces_closedUnseen_carriesTheReasonInItsHistory() {
        stored(VacancyFixture.create().closedUnseen());

        assertThat(traces().findAllTraces())
                .singleElement()
                .extracting(trace -> trace.history().getLast().closedReason())
                .isEqualTo(ClosedReason.UNSEEN);
    }

    @Test
    void findClosedUnseen_closedForEachReason_returnsUnseenOnly() {
        String unseen = stored(VacancyFixture.create().closedUnseen());
        String takenDown = stored(VacancyFixture.create().closedBeforeText());
        String waiting = stored(VacancyFixture.create().discovered());

        List<Vacancy> found = repository().findClosedUnseen("jobsch", List.of(unseen, takenDown, waiting));

        assertThat(found).extracting(Vacancy::id).containsExactly(unseen);
    }

    @Test
    void findClosedUnseen_postingOfOtherSource_findsNothing() {
        String unseen = stored(VacancyFixture.create().closedUnseen());

        List<Vacancy> found = repository().findClosedUnseen("swissdevjobs", List.of(unseen));

        assertThat(found).isEmpty();
    }

    @Test
    void findByIds_someStored_returnsThoseStored() {
        String one = stored(VacancyFixture.create().fetched());
        String other = stored(VacancyFixture.create().fetched());
        stored(VacancyFixture.create().fetched());

        List<Vacancy> found = repository().findByIds(List.of(one, other, UNKNOWN_ID));

        assertThat(found).extracting(Vacancy::id).containsExactlyInAnyOrder(one, other);
    }

    @Test
    void findByIds_none_findsNothing() {
        stored(VacancyFixture.create().fetched());

        List<Vacancy> found = repository().findByIds(List.of());

        assertThat(found).isEmpty();
    }

    @Test
    void findLinkedTo_linksOfEveryKind_returnsThoseToTheVacancy() {
        Vacancy original = repository().insert(discovered("jobsch", "a1"));
        Vacancy other = repository().insert(discovered("jobsch", "a2"));
        Vacancy doubtful = linkedTo("4000000101", original.id(), DuplicateLink.Kind.DOUBTFUL);
        Vacancy reposted = linkedTo("4000000103", original.id(), DuplicateLink.Kind.REPOSTED);
        linkedTo("4000000104", other.id(), DuplicateLink.Kind.PARALLEL);

        List<Vacancy> found = repository().findLinkedTo(original.id());

        assertThat(found).extracting(Vacancy::id).containsExactlyInAnyOrder(doubtful.id(), reposted.id());
    }

    private String stored(VacancyFixture fixture) {
        return StoredVacancies.store(repository(), fixture).id();
    }

    private static Waiting waitingInFetched() {
        return new Waiting(VacancyStatus.FETCHED, 2, NOW);
    }

    private static Lease leaseOf(VacancyStatus queue, int criteriaVersion, Instant expiresAt) {
        return new Lease("batch-1", queue, criteriaVersion, expiresAt);
    }

    @Test
    void countByStatus_mixedStatuses_countsThatStatus() {
        stored(VacancyFixture.create().fetched());
        stored(VacancyFixture.create().fetched());
        stored(VacancyFixture.create().passed(1));

        assertThat(repository().countByStatus(VacancyStatus.FETCHED)).isEqualTo(2);
    }

    @Test
    void findTitleRejections_mixed_returnsRoleAndWordOfRejected() {
        String rejected =
                stored(VacancyFixture.create().withRole("Junior Engineer").titleRejected("junior"));
        stored(VacancyFixture.create().fetched());

        assertThat(repository().findTitleRejections())
                .containsExactly(new TitleRejection(rejected, "Junior Engineer", "junior"));
    }

    @Test
    void findTitles_mixed_givesTitlesWithOutcomeWithoutMerged() {
        String rejected = stored(VacancyFixture.create()
                .withIdAndSource("a1")
                .withRole("Junior Engineer")
                .titleRejected("junior"));
        String green = stored(VacancyFixture.create()
                .withIdAndSource("a2")
                .withRole("Java Lead")
                .rated(Band.GREEN, 1));
        String red = stored(VacancyFixture.create()
                .withIdAndSource("a3")
                .withRole("Java Developer")
                .rated(Band.RED, 1));
        String filtered = stored(VacancyFixture.create()
                .withIdAndSource("a4")
                .withRole("Java Architect")
                .filteredBy(
                        List.of(
                                FilterResultFixture.rule("employment", "Befristet"),
                                FilterResultFixture.rule("language", "Deutsch C2")),
                        1));
        String blocked = stored(VacancyFixture.create()
                .withIdAndSource("a5")
                .withRole("Java Engineer")
                .companyBlocked());
        String legacy = stored(VacancyFixture.create()
                .withIdAndSource("a6")
                .withRole("Staff Engineer")
                .legacyWatched(1));
        stored(VacancyFixture.create()
                .withIdAndSource("a7")
                .withRole("Java Lead")
                .merged(green));

        assertThat(repository().findTitles())
                .containsExactlyInAnyOrder(
                        new StoredTitle(rejected, "Junior Engineer", TitleOutcome.UNRATED),
                        new StoredTitle(green, "Java Lead", TitleOutcome.GREEN),
                        new StoredTitle(red, "Java Developer", TitleOutcome.RED),
                        new StoredTitle(filtered, "Java Architect", TitleOutcome.FILTERED),
                        new StoredTitle(blocked, "Java Engineer", TitleOutcome.UNRATED),
                        new StoredTitle(legacy, "Staff Engineer", TitleOutcome.UNRATED));
    }

    @Test
    void findWaiting_mixedDates_freshestFirstByEarliestPostingThenDiscovery() {
        String undated = stored(VacancyFixture.create().withPostedAt(null).fetched());
        String olderOnSecondSite = stored(VacancyFixture.create()
                .withPostedAt(LocalDate.of(2026, 11, 9))
                .alsoOn("linkedin", "4000000101")
                .withPostedAt(LocalDate.of(2026, 11, 13))
                .fetched());
        String freshest = stored(
                VacancyFixture.create().withPostedAt(LocalDate.of(2026, 11, 12)).fetched());
        String sameDayEarlier = stored(VacancyFixture.create()
                .withPostedAt(LocalDate.of(2026, 11, 10))
                .withDiscoveredAt(NOW)
                .fetched());
        String sameDayLater = stored(VacancyFixture.create()
                .withPostedAt(LocalDate.of(2026, 11, 10))
                .withDiscoveredAt(LATER)
                .fetched());
        stored(VacancyFixture.create().passed(2));

        List<Vacancy> found = repository().findWaiting(waitingInFetched(), 10);

        assertThat(found)
                .extracting(Vacancy::id)
                .containsExactly(freshest, sameDayLater, sameDayEarlier, olderOnSecondSite, undated);
    }

    @Test
    void findWaiting_moreThanLimit_returnsFreshest() {
        stored(VacancyFixture.create().withPostedAt(LocalDate.of(2026, 11, 10)).fetched());
        String freshest = stored(
                VacancyFixture.create().withPostedAt(LocalDate.of(2026, 11, 12)).fetched());

        assertThat(repository().findWaiting(waitingInFetched(), 1))
                .extracting(Vacancy::id)
                .containsExactly(freshest);
    }

    @Test
    void findWaiting_leases_leavesOutLiveOnly() {
        stored(VacancyFixture.create().fetched().withLease(leaseOf(VacancyStatus.FETCHED, 2, LATER)));
        String expired = stored(VacancyFixture.create().fetched().withLease(leaseOf(VacancyStatus.FETCHED, 2, NOW)));
        String otherCriteria =
                stored(VacancyFixture.create().fetched().withLease(leaseOf(VacancyStatus.FETCHED, 1, LATER)));
        String otherQueue =
                stored(VacancyFixture.create().fetched().withLease(leaseOf(VacancyStatus.PASSED, 2, LATER)));

        List<Vacancy> found = repository().findWaiting(waitingInFetched(), 10);

        assertThat(found).extracting(Vacancy::id).containsExactlyInAnyOrder(expired, otherCriteria, otherQueue);
    }

    @Test
    void findWaitingOfCompanies_mixedCompanies_returnsThoseCompaniesFreshestFirst() {
        String older = stored(VacancyFixture.create()
                .withCompany("company-1", "Example AG")
                .withPostedAt(LocalDate.of(2026, 11, 10))
                .fetched());
        String fresher = stored(VacancyFixture.create()
                .withCompany("company-2", "Other AG")
                .withPostedAt(LocalDate.of(2026, 11, 12))
                .fetched());
        stored(VacancyFixture.create().withCompany("company-3", "Third AG").fetched());
        stored(VacancyFixture.create().withCompany(null, null).fetched());

        List<Vacancy> found =
                repository().findWaitingOfCompanies(waitingInFetched(), List.of("company-1", "company-2"));

        assertThat(found).extracting(Vacancy::id).containsExactly(fresher, older);
    }

    @Test
    void findWaitingScreenedWithOther_mixedVersions_returnsOtherVersions() {
        String older = stored(VacancyFixture.create().passed(1));
        stored(VacancyFixture.create().passed(2));

        List<Vacancy> found = repository().findWaitingScreenedWithOther(new Waiting(VacancyStatus.PASSED, 2, NOW));

        assertThat(found).extracting(Vacancy::id).containsExactly(older);
    }

    @Test
    void anyWaitingScreenedWithSame_onlyOtherVersion_isFalse() {
        stored(VacancyFixture.create().withCompany("company-2", "Other AG").passed(1));

        assertThat(repository().anyWaitingScreenedWithSame(new Waiting(VacancyStatus.PASSED, 2, NOW)))
                .isFalse();
    }

    @Test
    void anyWaitingScreenedWithSame_sameVersion_isTrue() {
        stored(VacancyFixture.create().withCompany("company-1", "Example AG").passed(2));

        assertThat(repository().anyWaitingScreenedWithSame(new Waiting(VacancyStatus.PASSED, 2, NOW)))
                .isTrue();
    }

    @Test
    void findWaiting_noted_isFoundWhole() {
        String id = stored(VacancyFixture.create()
                .withText("We build payment systems in Java.")
                .fetched());
        Vacancy noted = repository().findById(id).orElseThrow();
        noted.addDecision("Ask about the team", LATER);
        repository().update(noted);

        List<Vacancy> found = repository().findWaiting(waitingInFetched(), 1);

        assertThat(found)
                .singleElement(VacancyAssert.VACANCY)
                .hasSameStateAs(repository().findById(id).orElseThrow());
    }

    @Test
    void findWaitingOfCompanies_noted_isFoundWhole() {
        String id = stored(VacancyFixture.create()
                .withText("We build payment systems in Java.")
                .fetched());
        Vacancy noted = repository().findById(id).orElseThrow();
        noted.addDecision("Ask about the team", LATER);
        repository().update(noted);

        List<Vacancy> found = repository().findWaitingOfCompanies(waitingInFetched(), List.of("company-1"));

        assertThat(found)
                .singleElement(VacancyAssert.VACANCY)
                .hasSameStateAs(repository().findById(id).orElseThrow());
    }

    @Test
    void countLeased_mixedLeases_countsLiveOnly() {
        stored(VacancyFixture.create().fetched().withLease(leaseOf(VacancyStatus.FETCHED, 2, LATER)));
        stored(VacancyFixture.create().fetched().withLease(leaseOf(VacancyStatus.FETCHED, 2, NOW)));
        stored(VacancyFixture.create().fetched().withLease(leaseOf(VacancyStatus.FETCHED, 1, LATER)));
        stored(VacancyFixture.create().passed(2).withLease(leaseOf(VacancyStatus.FETCHED, 2, LATER)));

        assertThat(repository().countLeased(waitingInFetched())).isEqualTo(1);
    }

    @Test
    void anyLeaseRanOut_ranOutAfterSince_isTrue() {
        stored(VacancyFixture.create().fetched().withLease(leaseOf(VacancyStatus.FETCHED, 1, NOW)));

        assertThat(repository().anyLeaseRanOut(VacancyStatus.FETCHED, NOW.minusSeconds(60), LATER))
                .isTrue();
    }

    @Test
    void anyLeaseRanOut_ranOutBeforeSinceOrLive_isFalse() {
        stored(VacancyFixture.create().fetched().withLease(leaseOf(VacancyStatus.FETCHED, 1, NOW)));
        stored(VacancyFixture.create().fetched().withLease(leaseOf(VacancyStatus.FETCHED, 1, LATER.plusSeconds(60))));

        assertThat(repository().anyLeaseRanOut(VacancyStatus.FETCHED, NOW, LATER))
                .isFalse();
    }

    @Test
    void findEvaluatedBefore_mixed_returnsOlderVersionsOfThoseStatuses() {
        String older = stored(VacancyFixture.create()
                .withPostedAt(LocalDate.of(2026, 11, 13))
                .alsoOn("linkedin", "4000000101")
                .withPostedAt(null)
                .passed(1));
        stored(VacancyFixture.create().passed(2));
        stored(VacancyFixture.create().rated(Band.GREEN, 1));
        stored(VacancyFixture.create().companyBlocked());

        List<EvaluatedVacancy> found =
                repository().findEvaluatedBefore(List.of(VacancyStatus.PASSED, VacancyStatus.FILTERED), 2);

        assertThat(found)
                .containsExactly(
                        new EvaluatedVacancy(older, 1, LocalDate.of(2026, 11, 13), VacancyFixture.DISCOVERED_AT));
    }

    @Test
    void findUnscoredIds_mixedRatings_returnsUnscoredOutsideLegacyWatch() {
        String unscored = stored(
                VacancyFixture.create().ratedAs(new Rating("yellow", List.of(1), List.of(), "Lead scope.", null), 1));
        stored(VacancyFixture.create().rated(Band.GREEN, 1));
        stored(VacancyFixture.create().legacyWatched(1));
        stored(VacancyFixture.create().passed(1));

        assertThat(repository().findUnscoredIds()).containsExactly(unscored);
    }

    @Test
    void findRejectedSince_mixed_returnsRecentRejections() {
        String recent = stored(VacancyFixture.create().withDiscoveredAt(LATER).decided(VacancyStatus.REJECTED));
        stored(VacancyFixture.create().withDiscoveredAt(NOW).decided(VacancyStatus.REJECTED));
        stored(VacancyFixture.create().withDiscoveredAt(LATER).decided(VacancyStatus.SHORTLISTED));

        assertThat(repository().findRejectedSince(NOW)).extracting(Vacancy::id).containsExactly(recent);
    }

    @Test
    void countRejectionsSince_mixed_countsRecentRejectionsByReason() {
        stored(VacancyFixture.create()
                .withDiscoveredAt(LATER)
                .decided(VacancyStatus.REJECTED)
                .withRejectReason("minus_2", "Consulting"));
        stored(VacancyFixture.create()
                .withDiscoveredAt(LATER)
                .decided(VacancyStatus.REJECTED)
                .withRejectReason("minus_2", "Consulting"));
        stored(VacancyFixture.create()
                .withDiscoveredAt(NOW)
                .decided(VacancyStatus.REJECTED)
                .withRejectReason("too_far", "Too far"));
        stored(VacancyFixture.create().withDiscoveredAt(LATER).decided(VacancyStatus.CLOSED));

        assertThat(traces().countRejectionsSince(NOW)).containsExactly(entry("minus_2", 2));
    }

    @Test
    void findOtherMarksSince_mixed_returnsRecentOtherMarks() {
        stored(VacancyFixture.create()
                .passed(1)
                .withMarks(Mark.of("office"), Mark.other("Start date unclear"))
                .withEvaluatedAt(LATER));
        stored(VacancyFixture.create()
                .passed(1)
                .withMarks(Mark.other("Old mark"))
                .withEvaluatedAt(NOW));
        stored(VacancyFixture.create().passed(1).withMarks(Mark.of("office")).withEvaluatedAt(LATER));

        assertThat(traces().findOtherMarksSince(NOW)).containsExactly(new OtherMark("Start date unclear", LATER));
    }
}
