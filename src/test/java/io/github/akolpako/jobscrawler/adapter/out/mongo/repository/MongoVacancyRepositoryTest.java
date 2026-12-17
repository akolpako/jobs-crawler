package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.adapter.out.mongo.VacancyDocument;
import io.github.akolpako.jobscrawler.application.fake.StoredVacancies;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepositoryContract;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyTraces;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.Evaluation;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.evaluation.Finding;
import io.github.akolpako.jobscrawler.domain.evaluation.MinusQuote;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.RejectReason;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.fixture.CvCheckFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FilterResultFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.CardAdvice;
import io.github.akolpako.jobscrawler.domain.vacancy.CardMark;
import io.github.akolpako.jobscrawler.domain.vacancy.ClosedReason;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import io.github.akolpako.jobscrawler.domain.vacancy.Preparation;
import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyGroup;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

@MongoSliceTest
class MongoVacancyRepositoryTest extends VacancyRepositoryContract {

    private static final Instant NOW = Instant.parse("2026-11-14T08:00:00Z");
    private static final TitleRules RULES = VacancyCardFixture.RULES;
    private static final String OTHER_OVER_THIRTY = "Mission may mean contracting at a bank client for a year";

    @Autowired
    private MongoVacancyRepository repository;

    @Autowired
    private MongoOperations mongo;

    @Autowired
    private StoredDocuments documents;

    @Override
    protected VacancyRepository repository() {
        return repository;
    }

    @Override
    protected VacancyTraces traces() {
        return repository;
    }

    @Test
    void update_preparing_storesPreparationAsInPlan() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        repository.update(VacancyFixture.create()
                .withId(stored.id())
                .decided(VacancyStatus.PREPARING)
                .withPreparation(new Preparation(
                        NOW, "/notes/Example.md", List.of(new FileRef(FileRef.Kind.LETTER, "/notes/letter.pdf"))))
                .build());

        documents
                .assertThat(VacancyDocument.COLLECTION, stored.id())
                .hasField("preparation.notePath", "/notes/Example.md")
                .hasField("preparation.files[0].kind", "letter")
                .hasField("preparation.files[0].path", "/notes/letter.pdf")
                .hasField("status", "preparing");
    }

    @Test
    void insert_titleRejected_storesTitleMatch() {
        Vacancy stored = repository.insert(Vacancy.discover(
                VacancyCardFixture.create().withRole("Junior Engineer").build(), RULES, null, NOW));

        documents.assertThat(VacancyDocument.COLLECTION, stored.id()).hasField("titleMatch", "junior");
    }

    @Test
    void insert_newVacancy_storesKeysAndDatesAsInPlan() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));

        documents
                .assertThat(VacancyDocument.COLLECTION, stored.id())
                .hasField("status", "discovered")
                .hasField("sources[0].postedAt", "2026-11-13")
                .hasField("history[0].by", "system");
    }

    @Test
    void update_filtered_storesFilterAsInPlan() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        repository.update(VacancyFixture.create()
                .withId(stored.id())
                .withCompany("company-7", "Example AG")
                .filteredBy("language", "German C1 required", 3)
                .build());

        documents
                .assertThat(VacancyDocument.COLLECTION, stored.id())
                .hasField("companyId", "company-7")
                .hasField("criteriaVersion", 3)
                .hasField(
                        "filter",
                        new Document("verdict", "reject")
                                .append(
                                        "rules",
                                        List.of(new Document("criterion", "language")
                                                .append("quote", "German C1 required")))
                                .append("step", "filter"));
    }

    @Test
    void update_filteredByTwoRules_storesBothInFilterAndHistory() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        repository.update(VacancyFixture.create()
                .withId(stored.id())
                .filteredBy(
                        List.of(
                                FilterResultFixture.rule("employment", "Contract for 6 months"),
                                FilterResultFixture.rule("language", "German C1 required")),
                        3)
                .build());

        documents
                .assertThat(VacancyDocument.COLLECTION, stored.id())
                .hasField("filter.rules[0].criterion", "employment")
                .hasField("filter.rules[0].quote", "Contract for 6 months")
                .hasField("filter.rules[1].criterion", "language")
                .hasField("filter.rules[1].quote", "German C1 required")
                .hasField("history[1].rules", List.of("employment", "language"))
                .hasNoFields("filter.unconfirmed", "filter.criterion", "filter.quote", "history[0].rules");
    }

    @Test
    void update_filteredWithFoundForOneOfTwoRules_storesOnlyThatFoundAndReadsBothBack() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        Vacancy filtered = repository.update(VacancyFixture.create()
                .withId(stored.id())
                .filteredBy(
                        List.of(
                                FilterResultFixture.rule("employment", "Contract for 6 months"),
                                FilterResultFixture.rule("language", "German C1 required", "German C1")),
                        3)
                .build());

        documents
                .assertThat(VacancyDocument.COLLECTION, stored.id())
                .hasField("filter.rules[1].found", "German C1")
                .hasNoFields("filter.rules[0].found");
        assertThat(repository.findById(stored.id())).get(VacancyAssert.VACANCY).hasSameStateAs(filtered);
    }

    @Test
    void update_passedWithUnconfirmedRule_storesItWithoutRules() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        repository.update(VacancyFixture.create()
                .withId(stored.id())
                .passedUnconfirmed("language", "German C1 required", 3)
                .build());

        documents
                .assertThat(VacancyDocument.COLLECTION, stored.id())
                .hasField("filter.unconfirmed[0].criterion", "language")
                .hasField("filter.unconfirmed[0].quote", "German C1 required")
                .hasNoFields("filter.rules", "history[1].rules");
    }

    @Test
    void findById_filteredByTwoRules_readsBothInOrder() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        Vacancy filtered = repository.update(VacancyFixture.create()
                .withId(stored.id())
                .filteredBy(
                        List.of(
                                FilterResultFixture.rule("employment", "Contract for 6 months"),
                                FilterResultFixture.rule("language", "German C1 required")),
                        3)
                .build());

        assertThat(repository.findById(stored.id())).get(VacancyAssert.VACANCY).hasSameStateAs(filtered);
    }

    @Test
    void findById_filteredBeforeRatingCouldReject_readsFilterStep() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        repository.update(VacancyFixture.create()
                .withId(stored.id())
                .filteredBy("language", "German C1 required", 3)
                .build());
        mongo.updateFirst(
                Query.query(Criteria.where("_id").is(new ObjectId(stored.id()))),
                new Update().unset("filter.step"),
                VacancyDocument.COLLECTION);

        assertThat(repository.findById(stored.id()))
                .get()
                .extracting(vacancy ->
                        vacancy.evaluation().findFilter().orElseThrow().step())
                .isEqualTo(FilterResult.Step.FILTER);
    }

    @Test
    void update_rated_storesRatingAsInPlan() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        repository.update(
                VacancyFixture.create().withId(stored.id()).rated(Band.GREEN, 2).build());

        documents
                .assertThat(VacancyDocument.COLLECTION, stored.id())
                .hasField(
                        "rating",
                        new Document("group", "green")
                                .append("plus", List.of(1))
                                .append("minus", List.of())
                                .append("summary", "Lead scope.")
                                .append("raw", 2)
                                .append("score", 85)
                                .append("minusQuotes", List.of())
                                .append("missedQuotes", List.of())
                                .append("plusFound", List.of())
                                .append("minusFound", List.of()));
    }

    @Test
    void update_ratedWithFindings_readsThemBack() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        Rating rating = new Rating(
                "yellow",
                List.of(1),
                List.of(2),
                "Consultancy.",
                new Score(-1, 53),
                List.of(),
                List.of(),
                List.of(new Finding(1, "Senior with ownership")),
                List.of(new Finding(2, "Client placements")));
        repository.update(
                VacancyFixture.create().withId(stored.id()).ratedAs(rating, 1).build());

        documents
                .assertThat(VacancyDocument.COLLECTION, stored.id())
                .hasField("rating.plusFound", List.of(new Document("n", 1).append("words", "Senior with ownership")));
        assertThat(repository.findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .evaluation()
                .hasRating(rating);
    }

    @Test
    void findById_ratedBeforeFindings_readsNoFindings() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        repository.update(
                VacancyFixture.create().withId(stored.id()).rated(Band.GREEN, 2).build());
        mongo.updateFirst(
                Query.query(Criteria.where("_id").is(new ObjectId(stored.id()))),
                new Update().unset("rating.plusFound").unset("rating.minusFound"),
                VacancyDocument.COLLECTION);

        assertThat(repository.findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .evaluation()
                .hasRating(Rating.scored(List.of(1), List.of(), "Lead scope.", new Score(2, 85)));
    }

    @Test
    void findById_closedBeforeReasonsWereStored_readsItAsTakenDown() {
        String id = StoredVacancies.store(repository, VacancyFixture.create().closedUnseen())
                .id();
        mongo.updateFirst(
                Query.query(Criteria.where("_id").is(new ObjectId(id))),
                new Update().unset(VacancyDocument.CLOSED_REASON),
                VacancyDocument.COLLECTION);

        assertThat(repository.findById(id)).get(VacancyAssert.VACANCY).isClosedFor(ClosedReason.TAKEN_DOWN);
    }

    @Test
    void update_judgedCard_storesAdviceAndCriteriaVersion() {
        String id = StoredVacancies.store(
                        repository, VacancyFixture.create().withCardMark(new CardMark.Judged(CardAdvice.LATER, 3, NOW)))
                .id();

        documents
                .assertThat(VacancyDocument.COLLECTION, id)
                .hasField("card.advice", "later")
                .hasField("card.criteriaVersion", 3)
                .hasFields("card.at");
    }

    @Test
    void update_returnedByUser_storesUserAdviceWithoutCriteriaVersion() {
        String id = StoredVacancies.store(
                        repository, VacancyFixture.create().withCardMark(new CardMark.UserReturned(NOW)))
                .id();

        documents
                .assertThat(VacancyDocument.COLLECTION, id)
                .hasField("card.advice", "user")
                .hasNoFields("card.criteriaVersion");
    }

    @Test
    void findById_discoveredWithoutCard_readsItAsNotJudged() {
        ObjectId id = new ObjectId();
        Document stored = storedVacancy(id, "discovered");
        stored.remove("text");
        mongo.insert(stored, VacancyDocument.COLLECTION);

        assertThat(repository.findById(id.toHexString()))
                .get(VacancyAssert.VACANCY)
                .hasCardMark(null);
    }

    @Test
    void findById_cardOnOtherStatus_isNotRead() {
        ObjectId id = new ObjectId();
        mongo.insert(
                storedVacancy(id, "fetched").append("card", new Document("advice", "user").append("at", NOW)),
                VacancyDocument.COLLECTION);

        assertThat(repository.findById(id.toHexString()))
                .get(VacancyAssert.VACANCY)
                .hasStatus(VacancyStatus.FETCHED)
                .hasCardMark(null);
    }

    @Test
    void findById_closedUnseen_keepsTheReasonInItsHistory() {
        String id = StoredVacancies.store(repository, VacancyFixture.create().closedUnseen())
                .id();

        documents.assertThat(VacancyDocument.COLLECTION, id).hasField("history[1].closedReason", "unseen");
        assertThat(repository.findById(id))
                .get()
                .extracting(vacancy -> vacancy.history().getLast().closedReason())
                .isEqualTo(ClosedReason.UNSEEN);
    }

    @Test
    void findById_historyFromBeforeReasonsWereStored_readsNoReason() {
        String id = StoredVacancies.store(repository, VacancyFixture.create().closedBeforeText())
                .id();
        mongo.updateFirst(
                Query.query(Criteria.where("_id").is(new ObjectId(id))),
                new Update().unset("history.1.closedReason"),
                VacancyDocument.COLLECTION);

        assertThat(repository.findById(id))
                .get()
                .extracting(vacancy -> vacancy.history().getLast().closedReason())
                .isNull();
    }

    @Test
    void update_ratedWithQuotes_readsThemBack() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        Rating rating = new Rating(
                "yellow",
                List.of(1),
                List.of(2, 3),
                "Consultancy.",
                new Score(-2, 50),
                List.of(new MinusQuote(2, "We are a consulting firm.")),
                List.of(new MinusQuote(3, "Not in text")),
                List.of(),
                List.of());
        repository.update(
                VacancyFixture.create().withId(stored.id()).ratedAs(rating, 1).build());

        documents
                .assertThat(VacancyDocument.COLLECTION, stored.id())
                .hasField(
                        "rating.minusQuotes",
                        List.of(new Document("n", 2).append("quote", "We are a consulting firm.")));
        assertThat(repository.findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .evaluation()
                .hasRating(rating);
    }

    @Test
    void findById_ratedBeforeScores_readsTheRatingWithoutScore() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        repository.update(
                VacancyFixture.create().withId(stored.id()).rated(Band.GREEN, 2).build());
        mongo.updateFirst(
                Query.query(Criteria.where("_id").is(new ObjectId(stored.id()))),
                new Update()
                        .set(
                                "rating",
                                new Document("group", "A")
                                        .append("plus", List.of(1))
                                        .append("minus", List.of())
                                        .append("summary", "Lead scope.")),
                VacancyDocument.COLLECTION);

        assertThat(repository.findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .evaluation()
                .hasRating(new Rating("A", List.of(1), List.of(), "Lead scope.", null));
    }

    @Test
    void update_translated_storesBothLanguages() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        repository.update(VacancyFixture.create()
                .withId(stored.id())
                .rated(Band.GREEN, 2)
                .withTranslation(new Translation("de", MainLanguage.RU, "Мы строим платёжные системы.", NOW))
                .build());

        documents
                .assertThat(VacancyDocument.COLLECTION, stored.id())
                .hasField("translation.sourceLanguage", "de")
                .hasField("translation.targetLanguage", "ru")
                .hasField("translation.text", "Мы строим платёжные системы.");
    }

    @Test
    void findById_translationStoredWithoutTarget_readsEnglishTarget() {
        ObjectId id = new ObjectId();
        mongo.insert(
                storedVacancy(id, "new")
                        .append(
                                "translation",
                                new Document("sourceLanguage", "de")
                                        .append("text", "We build payment systems.")
                                        .append("at", NOW)),
                VacancyDocument.COLLECTION);

        assertThat(repository.findById(id.toHexString()))
                .get(VacancyAssert.VACANCY)
                .hasTranslation(new Translation("de", MainLanguage.EN, "We build payment systems.", NOW));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            de      | fr | Unknown language 'fr', use one of: en, ru, de
            Deutsch | en | sourceLanguage must be an ISO 639-1 code such as de or fr, not "Deutsch"
            """)
    void findById_brokenTranslationStored_throwsIllegalState(String source, String target, String message) {
        ObjectId id = new ObjectId();
        mongo.insert(
                storedVacancy(id, "new")
                        .append(
                                "translation",
                                new Document("sourceLanguage", source)
                                        .append("targetLanguage", target)
                                        .append("text", "We build payment systems.")
                                        .append("at", NOW)),
                VacancyDocument.COLLECTION);

        assertThatThrownBy(() -> repository.findById(id.toHexString()))
                .isExactlyInstanceOf(IllegalStateException.class)
                .hasMessage("A stored translation is broken: " + message)
                .hasCauseInstanceOf(InvalidValueException.class);
    }

    @Test
    void findById_englishMarkStoredWithoutTarget_readsEqualLanguages() {
        ObjectId id = new ObjectId();
        mongo.insert(
                storedVacancy(id, "new").append("translation", new Document("sourceLanguage", "en").append("at", NOW)),
                VacancyDocument.COLLECTION);

        assertThat(repository.findById(id.toHexString()))
                .get(VacancyAssert.VACANCY)
                .hasTranslation(new Translation("en", MainLanguage.EN, null, NOW));
    }

    @Test
    void findById_storedBeforeEvaluation_readsNoEvaluation() {
        ObjectId id = new ObjectId();
        mongo.insert(storedVacancy(id, "fetched"), VacancyDocument.COLLECTION);

        assertThat(repository.findById(id.toHexString()))
                .get()
                .extracting(
                        Vacancy::status,
                        Vacancy::evaluation,
                        Vacancy::companyId,
                        Vacancy::rejection,
                        Vacancy::translation)
                .containsExactly(VacancyStatus.FETCHED, Evaluation.NONE, null, Optional.empty(), null);
    }

    @Test
    void findById_storedRejectedInPreparation_readsReasonAndPreparation() {
        ObjectId id = new ObjectId();
        mongo.insert(
                storedVacancy(id, "rejected")
                        .append("rejectReason", "minus_2")
                        .append("rejectLabel", "Consulting")
                        .append(
                                "preparation",
                                new Document("startedAt", NOW)
                                        .append("notePath", "/notes/Example.md")
                                        .append("files", List.of())),
                VacancyDocument.COLLECTION);

        assertThat(repository.findById(id.toHexString()))
                .get(VacancyAssert.VACANCY)
                .isRejectedFor("minus_2", "Consulting")
                .hasPreparation(new Preparation(NOW, "/notes/Example.md", List.of()));
    }

    @Test
    void findById_storedOtherMarkUnderTheEarlierLimit_readsItsText() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        repository.update(VacancyFixture.create().withId(stored.id()).passed(3).build());
        mongo.updateFirst(
                Query.query(Criteria.where("_id").is(new ObjectId(stored.id()))),
                new Update().set("marks", List.of(new Document("key", "other").append("text", OTHER_OVER_THIRTY))),
                VacancyDocument.COLLECTION);

        assertThat(repository.findById(stored.id()))
                .get(VacancyAssert.VACANCY)
                .evaluation()
                .hasMarks(new Mark("other", OTHER_OVER_THIRTY));
    }

    @Test
    void findById_storedAttrsWithoutEmploymentType_readsItAsMissing() {
        ObjectId id = new ObjectId();
        mongo.insert(
                storedVacancy(id, "fetched")
                        .append("attrs", new Document("salaryFrom", 100000).append("language", "de: Fluent")),
                VacancyDocument.COLLECTION);

        assertThat(repository.findById(id.toHexString()))
                .get()
                .extracting(Vacancy::attrs)
                .isEqualTo(new Attrs(100000, null, "CHF", "de: Fluent", null, null));
    }

    @Test
    void update_linkedDuplicate_storesTheLinkAsInPlan() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        stored.linkDuplicate(new DuplicateLink("0123456789abcdef01234567", 0.74, DuplicateLink.Kind.DOUBTFUL));

        repository.update(stored);

        documents
                .assertThat(VacancyDocument.COLLECTION, stored.id())
                .hasField("duplicateOf.vacancyId", "0123456789abcdef01234567")
                .hasField("duplicateOf.similarity", 0.74)
                .hasField("duplicateOf.kind", "doubtful");
    }

    @Test
    void update_takenDown_storesTheTimeInTheSource() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        stored.takePostingDown("jobsch", NOW);

        repository.update(stored);

        documents.assertThat(VacancyDocument.COLLECTION, stored.id()).hasField("sources[0].goneAt", Date.from(NOW));
    }

    @Test
    void findById_storedBeforeDuplicates_readsNoLinkAndSourcesStillListed() {
        ObjectId id = new ObjectId();
        mongo.insert(storedVacancy(id, "fetched"), VacancyDocument.COLLECTION);

        assertThat(repository.findById(id.toHexString()))
                .get(VacancyAssert.VACANCY)
                .hasNoDuplicate()
                .hasTakenDownPostings();
    }

    @Test
    void findById_storedBeforePlaces_readsNoPlaces() {
        ObjectId id = new ObjectId();
        mongo.insert(storedVacancy(id, "fetched").append("city", "Zug"), VacancyDocument.COLLECTION);

        assertThat(repository.findById(id.toHexString()))
                .get(VacancyAssert.VACANCY)
                .hasPlaces();
    }

    @Test
    void insert_city_storesItsPlaceKey() {
        Vacancy stored = repository.insert(Vacancy.discover(
                VacancyCardFixture.create().withCity("8005 Zürich").build(), RULES, null, NOW));

        documents
                .assertThat(VacancyDocument.COLLECTION, stored.id())
                .hasField("placeKey", "zurich")
                .hasField("placeIds", List.of());
    }

    @Test
    void insert_employmentType_storesItInAttrs() {
        Vacancy stored = repository.insert(Vacancy.discover(
                VacancyCardFixture.create()
                        .withAttrs(new Attrs(null, null, null, null, null, "Full-time"))
                        .build(),
                RULES,
                null,
                NOW));

        documents.assertThat(VacancyDocument.COLLECTION, stored.id()).hasField("attrs.employmentType", "Full-time");
    }

    @Test
    void findById_storedCompanyBlocked_readsBlockedWithoutCriteria() {
        ObjectId id = new ObjectId();
        mongo.insert(
                storedVacancy(id, "filtered")
                        .append("evaluatedAt", NOW)
                        .append(
                                "filter",
                                new Document("verdict", "reject")
                                        .append("rules", List.of(new Document("criterion", "company_blocked")))
                                        .append("step", "filter")),
                VacancyDocument.COLLECTION);

        assertThat(repository.findById(id.toHexString()))
                .get()
                .extracting(Vacancy::evaluation)
                .isEqualTo(new Evaluation.CompanyBlocked(NOW));
    }

    @Test
    void findById_storedTitleMatchOfAnotherStatus_isNotRead() {
        ObjectId id = new ObjectId();
        mongo.insert(storedVacancy(id, "discovered").append("titleMatch", "junior"), VacancyDocument.COLLECTION);

        assertThat(repository.findById(id.toHexString()))
                .get()
                .extracting(Vacancy::titleMatch)
                .isEqualTo(Optional.empty());
    }

    @Test
    void update_prepared_storesCvCheckFlat() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        repository.update(VacancyFixture.create()
                .withId(stored.id())
                .decided(VacancyStatus.PREPARED)
                .withCvCheck(CvCheckFixture.parsed().withCheckedAt(NOW).build())
                .build());

        documents
                .assertThat(VacancyDocument.COLLECTION, stored.id())
                .hasField("preparation.cvCheck.method", "resume_matcher")
                .hasField("preparation.cvCheck.file", CvCheckFixture.CV_FILE)
                .hasField("preparation.cvCheck.checkedAt", Date.from(NOW))
                .hasField("preparation.cvCheck.extractability", "full")
                .hasField("preparation.cvCheck.parseIssues", List.of("The photo is skipped."))
                .hasField("preparation.cvCheck.gaps", List.of("Kafka Streams", "Terraform"));
    }

    @ParameterizedTest
    @CsvSource({"PREPARING", "PREPARED"})
    void update_legacyPreparationWithCvCheckApplied_keepsCvCheck(VacancyStatus legacy) {
        Vacancy read = storedLegacyWithCvCheck(legacy);
        read.markApplied(Actor.USER, NOW.plusSeconds(60));

        repository.update(read);

        documents
                .assertThat(VacancyDocument.COLLECTION, read.id())
                .hasField("status", "applied")
                .hasField("preparation.cvCheck.method", "resume_matcher")
                .hasField("preparation.cvCheck.gaps", List.of("Kafka Streams", "Terraform"));
    }

    @ParameterizedTest
    @CsvSource({"PREPARING", "PREPARED"})
    void update_legacyPreparationWithCvCheckRejected_keepsCvCheck(VacancyStatus legacy) {
        Vacancy read = storedLegacyWithCvCheck(legacy);
        read.reject(RejectReason.other(), Actor.USER, NOW.plusSeconds(60));

        repository.update(read);

        documents
                .assertThat(VacancyDocument.COLLECTION, read.id())
                .hasField("status", "rejected")
                .hasField("preparation.cvCheck.method", "resume_matcher")
                .hasField("preparation.cvCheck.gaps", List.of("Kafka Streams", "Terraform"));
    }

    private Vacancy storedLegacyWithCvCheck(VacancyStatus legacy) {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        repository.update(VacancyFixture.create()
                .withId(stored.id())
                .decided(legacy)
                .withCvCheck(CvCheckFixture.parsed().withCheckedAt(NOW).build())
                .build());
        return repository.findById(stored.id()).orElseThrow();
    }

    @Test
    void update_preparing_storesWordsOnlyCvCheckWithoutParse() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        repository.update(VacancyFixture.create()
                .withId(stored.id())
                .decided(VacancyStatus.PREPARING)
                .withCvCheck(CvCheckFixture.wordsOnly().build())
                .build());

        documents
                .assertThat(VacancyDocument.COLLECTION, stored.id())
                .hasField("preparation.cvCheck.method", "keywords")
                .hasField("preparation.cvCheck.gaps", List.of("Kotlin", "Azure"))
                .hasNoFields("preparation.cvCheck.extractability", "preparation.cvCheck.parseIssues");
    }

    @Test
    void findById_storedPreparationBeforeCvChecks_readsNoCheck() {
        ObjectId id = new ObjectId();
        mongo.insert(
                storedVacancy(id, "prepared")
                        .append(
                                "preparation",
                                new Document("startedAt", NOW)
                                        .append(
                                                "files",
                                                List.of(new Document("kind", "cv")
                                                        .append("path", CvCheckFixture.CV_FILE)))),
                VacancyDocument.COLLECTION);

        assertThat(repository.findById(id.toHexString()))
                .get(VacancyAssert.VACANCY)
                .hasPreparation(new Preparation(NOW, null, List.of(CvCheckFixture.CV)))
                .hasCvCheck(null);
    }

    @Test
    void findById_storedResumeMatcherCheckWithoutExtractability_throws() {
        ObjectId id = new ObjectId();
        mongo.insert(
                storedVacancy(id, "prepared")
                        .append(
                                "preparation",
                                new Document("startedAt", NOW)
                                        .append(
                                                "files",
                                                List.of(new Document("kind", "cv")
                                                        .append("path", CvCheckFixture.CV_FILE)))
                                        .append(
                                                "cvCheck",
                                                new Document("method", "resume_matcher")
                                                        .append("file", CvCheckFixture.CV_FILE)
                                                        .append("checkedAt", NOW)
                                                        .append("gaps", List.of("Terraform")))),
                VacancyDocument.COLLECTION);

        assertThatThrownBy(() -> repository.findById(id.toHexString()))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("has no extractability");
    }

    @Test
    void findById_storedKeywordsCheckWithExtractability_throws() {
        ObjectId id = new ObjectId();
        mongo.insert(
                storedVacancy(id, "prepared")
                        .append(
                                "preparation",
                                new Document("startedAt", NOW)
                                        .append(
                                                "files",
                                                List.of(new Document("kind", "cv")
                                                        .append("path", CvCheckFixture.CV_FILE)))
                                        .append(
                                                "cvCheck",
                                                new Document("method", "keywords")
                                                        .append("file", CvCheckFixture.CV_FILE)
                                                        .append("checkedAt", NOW)
                                                        .append("extractability", "full"))),
                VacancyDocument.COLLECTION);

        assertThatThrownBy(() -> repository.findById(id.toHexString()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("only a parse gives");
    }

    @Test
    void findById_storedCheckOverTheLimitOfGaps_throwsIllegalState() {
        ObjectId id = new ObjectId();
        List<String> thirtyOneGaps =
                IntStream.rangeClosed(1, 31).mapToObj(i -> "word" + i).toList();
        mongo.insert(
                storedVacancy(id, "prepared")
                        .append(
                                "preparation",
                                new Document("startedAt", NOW)
                                        .append(
                                                "files",
                                                List.of(new Document("kind", "cv")
                                                        .append("path", CvCheckFixture.CV_FILE)))
                                        .append(
                                                "cvCheck",
                                                new Document("method", "keywords")
                                                        .append("file", CvCheckFixture.CV_FILE)
                                                        .append("checkedAt", NOW)
                                                        .append("gaps", thirtyOneGaps))),
                VacancyDocument.COLLECTION);

        assertThatThrownBy(() -> repository.findById(id.toHexString()))
                .isExactlyInstanceOf(IllegalStateException.class)
                .hasMessageContaining("is broken: cvCheck.gaps holds 31 words, at most 30")
                .hasCauseInstanceOf(InvalidValueException.class);
    }

    @Test
    void findById_storedPreparingWithoutPreparation_throws() {
        ObjectId id = new ObjectId();
        mongo.insert(storedVacancy(id, "preparing"), VacancyDocument.COLLECTION);

        assertThatThrownBy(() -> repository.findById(id.toHexString()))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("without a preparation");
    }

    @Test
    void update_merged_storesThePrimaryAsInPlan() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        stored.mergeInto("0123456789abcdef01234567", Actor.SYSTEM, NOW);

        repository.update(stored);

        documents
                .assertThat(VacancyDocument.COLLECTION, stored.id())
                .hasField("status", "merged")
                .hasField("mergedInto", "0123456789abcdef01234567");
    }

    @Test
    void update_notMerged_storesNoPrimary() {
        Vacancy stored =
                repository.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));

        documents.assertThat(VacancyDocument.COLLECTION, stored.id()).hasNoFields("mergedInto");
    }

    @Test
    void findById_storedMergedWithoutPrimary_throws() {
        ObjectId id = new ObjectId();
        mongo.insert(storedVacancy(id, "merged"), VacancyDocument.COLLECTION);

        assertThatThrownBy(() -> repository.findById(id.toHexString()))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("has no mergedInto");
    }

    @Test
    void findById_mergedBeforeMergedStatus_readsOneVacancyWithBothPostings() {
        ObjectId id = new ObjectId();
        mongo.insert(mergedByTheOldServer(id), VacancyDocument.COLLECTION);

        assertThat(repository.findById(id.toHexString()))
                .get(VacancyAssert.VACANCY)
                .hasStatus(VacancyStatus.NEW)
                .hasPostings("jobsch:a1", "linkedin:4000000101");
    }

    @Test
    void update_mergedBeforeMergedStatusTakenDownOnOneSite_staysOpen() {
        ObjectId id = new ObjectId();
        mongo.insert(mergedByTheOldServer(id), VacancyDocument.COLLECTION);
        Vacancy stored = repository.findById(id.toHexString()).orElseThrow();
        new VacancyGroup(stored, List.of()).takenDown(id.toHexString(), "jobsch", NOW);

        repository.update(stored);

        assertThat(repository.findById(id.toHexString()))
                .get(VacancyAssert.VACANCY)
                .hasStatus(VacancyStatus.NEW)
                .hasTakenDownPostings("jobsch:a1");
    }

    @Test
    void update_mergedBeforeMergedStatusTakenDownOnBothSites_isClosed() {
        ObjectId id = new ObjectId();
        mongo.insert(mergedByTheOldServer(id), VacancyDocument.COLLECTION);
        Vacancy stored = repository.findById(id.toHexString()).orElseThrow();
        VacancyGroup group = new VacancyGroup(stored, List.of());
        group.takenDown(id.toHexString(), "jobsch", NOW);
        group.takenDown(id.toHexString(), "linkedin", NOW);

        repository.update(stored);

        assertThat(repository.findById(id.toHexString()))
                .get(VacancyAssert.VACANCY)
                .hasStatus(VacancyStatus.CLOSED);
    }

    private static Document mergedByTheOldServer(ObjectId id) {
        return storedVacancy(id, "new")
                .append("version", 3L)
                .append("filter", new Document("verdict", "pass").append("step", "filter"))
                .append(
                        "rating",
                        new Document("group", "green")
                                .append("plus", List.of(1))
                                .append("minus", List.of())
                                .append("summary", "Fits")
                                .append("raw", 2)
                                .append("score", 85))
                .append("criteriaVersion", 1)
                .append("evaluatedAt", NOW)
                .append(
                        "sources",
                        List.of(
                                new Document("source", "jobsch")
                                        .append("externalId", "a1")
                                        .append("url", "https://www.jobs.ch/en/vacancies/detail/a1/")
                                        .append("lastSeenAt", NOW),
                                new Document("source", "linkedin")
                                        .append("externalId", "4000000101")
                                        .append("url", "https://www.linkedin.com/jobs/view/4000000101/")
                                        .append("lastSeenAt", NOW)));
    }

    private static Document storedVacancy(ObjectId id, String status) {
        return new Document("_id", id)
                .append("company", "Example AG")
                .append("role", "Java Engineer")
                .append(
                        "sources",
                        List.of(new Document("source", "jobsch")
                                .append("externalId", "a1")
                                .append("url", "https://www.jobs.ch/en/vacancies/detail/a1/")
                                .append("lastSeenAt", NOW)))
                .append("attrs", new Document())
                .append("status", status)
                .append("text", "Java.")
                .append(
                        "history",
                        List.of(new Document("at", NOW)
                                .append("to", "discovered")
                                .append("by", "system")));
    }
}
