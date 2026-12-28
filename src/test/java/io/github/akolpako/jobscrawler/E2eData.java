package io.github.akolpako.jobscrawler;

import io.github.akolpako.jobscrawler.application.fake.E2eModelClient;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.ManagePlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.TownFilesUseCase;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.duplicate.DuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.TownRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.Company.Brief;
import io.github.akolpako.jobscrawler.domain.company.Company.Briefs;
import io.github.akolpako.jobscrawler.domain.company.Company.InterviewStyle;
import io.github.akolpako.jobscrawler.domain.company.Company.RedFlag;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.SourceLimits;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.duplicate.CandidateStanding;
import io.github.akolpako.jobscrawler.domain.duplicate.PairRule;
import io.github.akolpako.jobscrawler.domain.duplicate.PairVerdict;
import io.github.akolpako.jobscrawler.domain.duplicate.TitleMatch;
import io.github.akolpako.jobscrawler.domain.duplicate.UserVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.Finding;
import io.github.akolpako.jobscrawler.domain.evaluation.MinusQuote;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.RejectReason;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvCheckFixture;
import io.github.akolpako.jobscrawler.domain.fixture.DuplicateDecisionFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FilterResultFixture;
import io.github.akolpako.jobscrawler.domain.fixture.LegacyVacancies;
import io.github.akolpako.jobscrawler.domain.fixture.PairSignalsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.place.TownFile;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.CvCheck;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import io.github.akolpako.jobscrawler.domain.vacancy.Preparation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyState;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.locks.LockSupport;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.bson.Document;
import org.bson.types.Binary;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.mongodb.core.MongoOperations;

/**
 * The data of the end-to-end tests of the UI ({@code ui/e2e}): the Review lists of the example preset's criteria with
 * fixed vacancies and companies. Settings, criteria and sources come from the preset; the sources are switched off,
 * so nothing the tests do reaches a job site. A source {@code careers} without an adapter is stored next to them.
 * The places are a small tree of Switzerland marked the way the agent marks spellings, with a second Cham that looks
 * like the first, two spellings the agent could not mark and one that still waits for it. A LinkedIn posting of
 * the settlement vacancy is merged into it, and two vacancies of Mittelland Mobility were found alike and kept apart
 * by the user: the journal of duplicates holds both. Helvetic Payments has a brief with a list, and the company
 * of the place cards a name too long for one line.
 */
final class E2eData {

    private static final String SOURCES_AS_LOADED = "e2e_sources_as_loaded";
    private static final String SETTINGS_AS_LOADED = "e2e_settings_as_loaded";
    private static final String CRITERIA_AS_LOADED = "e2e_criteria_as_loaded";
    /** The made-up site of the stand that declares its terms; only a database without a preset has its config. */
    static final String TERMS_SITE = "examplejobs";

    /** A source stored without an adapter in this server, as a preset may carry one. */
    private static final SourceConfig WITHOUT_ADAPTER =
            SourceConfig.unsaved("careers", false, List.of("java"), List.of(), new SourceLimits(5, 20, 1000, 60, 100));
    /**
     * Kept by a reset: the copies of what the preset loaded, the towns of Switzerland, downloaded from the saved file
     * once per server rather than for every test, and the schema number of the start, which an export writes into its
     * archive.
     */
    private static final Set<String> KEPT =
            Set.of(SOURCES_AS_LOADED, SETTINGS_AS_LOADED, CRITERIA_AS_LOADED, "towns", "town_files", "schema");

    private static final Instant TOWNS_AT = Instant.parse("2026-11-19T08:00:00Z");
    private static final int TOWNS_WAIT_SECONDS = 30;
    private static final Instant DISCOVERED_AT = Instant.parse("2026-11-12T07:00:00Z");
    private static final Instant UNSEEN_AT = DISCOVERED_AT.plus(Duration.ofDays(30));
    /** Older than three months on any day the tests run, so Companies always calls the brief old. */
    private static final LocalDate CHECKED_AT = LocalDate.of(2026, 7, 10);

    private static final Map<Integer, String> PLUS_FOUND = Map.of(
            1, "Staff scope",
            2, "Java, Spring, Kafka",
            3, "Regulated domain",
            4, "Own product",
            5, "Range reaches target");
    private static final Map<Integer, String> MINUS_FOUND = Map.of(
            1, "Low ceiling",
            2, "Client placements",
            3, "Three office days",
            4, "Half Angular",
            5, "Recent layoffs");
    private static final String LONG_OTHER_REASON = "Full-stack with a large frontend share in the requirements";

    private static final String PAYMENTS_BRIEF = """
            Card and instant payment processor owned by Swiss banks, about 900 people.
            - Runs the clearing of instant payments for 40 banks
            - Engineering in Bern and Zürich, English as the working language
            - Interviews: a call, a take-home task and a day on site""";

    private static final Attrs SETTLEMENT_PAY = new Attrs(96000, 120000, "EUR", null, null, null);
    private static final String PAYMENTS_TEXT = """
            Helvetic Payments runs the card and instant payment platform for Swiss banks.

            What you will do:
            - Own the architecture of the settlement services in Java 21 and Spring Boot
            - Lead design reviews and mentor four engineers
            - Run Kafka pipelines that move millions of payments a day

            English is our working language; German is a plus. Two office days a week in Bern.""";

    /** Names PostgreSQL, which the invented CV of the end-to-end tests has, and AWS, which it lacks. */
    private static final String CUSTOMER_DATA_TEXT = """
            Aare Data AG keeps the customer records of Swiss insurers.

            What you will do:
            - Own the customer data platform in Java and PostgreSQL
            - Move its services to AWS with the team

            English is our working language.""";

    private static final String JUNIOR_GERMAN_TEXT = """
            Aare Data AG sucht einen Junior Java Developer für das Kundendaten-Team in Bern.

            Dein Profil:
            - Erste Erfahrung mit Java und Spring Boot
            - Fliessend Deutsch (C1) ist Pflicht""";
    private static final String CONSULTING_TEXT = """
            Lakeside Consulting places engineers with banks and insurers across Switzerland.

            Your profile:
            - You join our client teams on site for the length of each project
            - Half of the work is Angular and TypeScript in the client's frontend
            - Java and Spring Boot for the services behind it""";

    private static final String APPLICATIONS = "/Users/me/Documents/applications/Aare Data/";
    private static final Instant SHORTLISTED_AT = Instant.parse("2026-11-18T09:00:00Z");
    private static final Instant PREPARING_AT = Instant.parse("2026-11-19T09:00:00Z");
    private static final Instant PREPARED_AT = Instant.parse("2026-11-21T09:00:00Z");
    private static final String SQUARE_LOGO = "https://media.jobs.ch/images/helvetic-payments";
    private static final String WIDE_LOGO = "https://static.swissdevjobs.ch/logo-images/lakeside-consulting.png";
    private static final Instant LOGO_AT = Instant.parse("2026-11-20T08:00:00Z");

    private final MongoOperations mongo;
    private final VacancyRepository vacancies;
    private final CompanyRepository companies;
    private final SourceConfigRepository sources;
    private final PlaceRepository places;
    private final TownRepository towns;
    private final TownFilesUseCase townFiles;
    private final ManagePlacesUseCase markPlaces;
    private final DuplicateDecisionRepository decisions;
    private final ConfigureUseCase configure;

    E2eData(
            MongoOperations mongo,
            VacancyRepository vacancies,
            CompanyRepository companies,
            SourceConfigRepository sources,
            Places places,
            ManagePlacesUseCase markPlaces,
            DuplicateDecisionRepository decisions,
            ConfigureUseCase configure) {
        this.mongo = mongo;
        this.vacancies = vacancies;
        this.companies = companies;
        this.sources = sources;
        this.places = places.places();
        this.towns = places.towns();
        this.townFiles = places.townFiles();
        this.markPlaces = markPlaces;
        this.decisions = decisions;
        this.configure = configure;
    }

    /** Where the places are stored: the places with their spellings, and the towns of the countries. */
    record Places(PlaceRepository places, TownRepository towns, TownFilesUseCase townFiles) {}

    /**
     * Empties everything but the preset's settings, criteria and sources, and stores the data again. Versions of the
     * criteria saved by a test are dropped: the preset's first version is active again. The settings and the sources
     * go back to how the preset loaded them, the sources switched off, so a test that changed one does not leave the
     * change to the next.
     */
    void reset() {
        resetWith(() -> {
            seed();
            seedPlaces();
        });
    }

    /** As {@link #reset()}, with the vacancies, companies and places that {@code data} stores instead of the usual ones. */
    void resetWith(Runnable data) {
        empty();
        dropOtherTowns();
        restore(SETTINGS_AS_LOADED, "settings");
        restore(CRITERIA_AS_LOADED, "criteria");
        restore(SOURCES_AS_LOADED, "sources");
        data.run();
        settleTowns();
    }

    /**
     * Empties everything, the preset's settings, criteria and sources included, as on a new installation that was
     * started without a preset: only the default config of every adapter, switched off, is stored again, as at the
     * start of a server. The next {@link #reset()} brings the rest back.
     */
    void resetEmpty() {
        empty();
        configure.addMissingSources();
    }

    private void empty() {
        keepWhatThePresetLoaded();
        for (String collection : mongo.getCollectionNames()) {
            if (!KEPT.contains(collection)) {
                mongo.getCollection(collection).deleteMany(new Document());
            }
        }
    }

    /**
     * On the first reset of a server copies what the preset loaded: the settings, the first version of the criteria
     * and the sources, switched off and with {@link #WITHOUT_ADAPTER} next to them.
     */
    private void keepWhatThePresetLoaded() {
        if (mongo.getCollection(SOURCES_AS_LOADED).countDocuments() > 0) {
            return;
        }
        mongo.getCollection("sources").deleteOne(new Document("_id", TERMS_SITE));
        for (SourceConfig source : sources.findAll()) {
            if (source.enabled()) {
                sources.save(source.withEnabled(false));
            }
        }
        sources.save(WITHOUT_ADAPTER);
        copy("sources", SOURCES_AS_LOADED, mongo.getCollection("sources").find().into(new ArrayList<>()));
        copy(
                "settings",
                SETTINGS_AS_LOADED,
                mongo.getCollection("settings").find().into(new ArrayList<>()));
        Document first = mongo.getCollection("criteria")
                .find()
                .sort(new Document("_id", 1))
                .first();
        copy("criteria", CRITERIA_AS_LOADED, first == null ? List.of() : List.of(first));
    }

    private void copy(String from, String to, List<Document> documents) {
        if (documents.isEmpty()) {
            throw new IllegalStateException("The preset loaded no " + from);
        }
        mongo.getCollection(to).insertMany(documents);
    }

    private void restore(String copy, String collection) {
        mongo.getCollection(collection)
                .insertMany(mongo.getCollection(copy).find().into(new ArrayList<>()));
    }

    /** Drops the towns a test downloaded for another country: it has none again for the next test. */
    private void dropOtherTowns() {
        towns.findFiles().stream()
                .map(TownFile::country)
                .filter(country -> !"CH".equals(country))
                .forEach(towns::deleteFile);
    }

    /**
     * Downloads the towns of a stored Switzerland that has none, from the saved file, as on the user's word: the sites
     * of the data are switched off, so the server would not. Waits for the download and dates it 19 Nov, so that the
     * page always says the same.
     */
    private void settleTowns() {
        if (towns.findFile("CH").isEmpty()) {
            places.findAll().stream()
                    .filter(place -> place.kind() == PlaceKind.COUNTRY && "CH".equals(place.code()))
                    .forEach(switzerland -> townFiles.download(switzerland.id()));
        }
        Instant until = Instant.now().plusSeconds(TOWNS_WAIT_SECONDS);
        while (towns.findFile("CH")
                .filter(file -> file.state() instanceof TownFile.State.Loading)
                .isPresent()) {
            if (Instant.now().isAfter(until)) {
                throw new IllegalStateException("The towns of Switzerland did not download");
            }
            LockSupport.parkNanos(Duration.ofMillis(50).toNanos());
        }
        mongo.getCollection("town_files")
                .updateOne(new Document("_id", "CH"), new Document("$set", new Document("at", Date.from(TOWNS_AT))));
    }

    private void seed() {
        Company payments = companies.insert(CompanyFixture.create()
                .unsaved()
                .withName("Helvetic Payments AG")
                .withInterviewStyle(InterviewStyle.PRACTICAL)
                .withRating(4.1, 86, "kununu")
                .withBrief(new Briefs(new Brief(PAYMENTS_BRIEF, CHECKED_AT), null))
                .withLogoStored(SQUARE_LOGO, LOGO_AT)
                .build());
        storeLogo(payments, "logos/e2e-square-128.png");
        Company mobility = companies.insert(CompanyFixture.create()
                .unsaved()
                .withName("Mittelland Mobility AG")
                .build());
        Company data = companies.insert(
                CompanyFixture.create().unsaved().withName("Aare Data AG").build());
        Company rail = companies.insert(CompanyFixture.create()
                .unsaved()
                .withName("Alpine Rail Systems AG")
                .withRedFlags(new RedFlag(
                        "Cut 120 jobs in engineering",
                        "https://example.com/alpine-rail",
                        YearMonth.now(ZoneId.of("Europe/Zurich")).minusMonths(2)))
                .build());
        Company consulting = companies.insert(CompanyFixture.create()
                .unsaved()
                .withName("Lakeside Consulting GmbH")
                .withLogoStored(WIDE_LOGO, LOGO_AT)
                .build());
        storeLogo(consulting, "logos/e2e-wide-128.png");
        Company bigtech = companies.insert(CompanyFixture.create()
                .unsaved()
                .withName("Bigtech Inc")
                .withWatch()
                .build());

        Vacancy settlement = storeCollectedThenRated(
                SETTLEMENT_PAY,
                "a1",
                "Staff Software Engineer, Payments Settlement and Instant Pay",
                payments,
                LocalDate.of(2026, 11, 16),
                scoredWithExampleWeights(
                        List.of(1, 2, 3, 4),
                        List.of(),
                        "Staff scope on the settlement platform; Java, Spring and Kafka."),
                PAYMENTS_TEXT);
        Vacancy leadJava = storeCollectedThenRated(
                "a2",
                "Lead Java Engineer",
                mobility,
                LocalDate.of(2026, 11, 15),
                scoredWithExampleWeights(List.of(1, 2, 3), List.of(), "Leads the ticketing backend team."),
                null);
        storeCollectedThenRated(
                "a3",
                "Senior Backend Engineer (Java)",
                data,
                LocalDate.of(2026, 11, 14),
                scoredWithExampleWeights(List.of(1, 2, 3), List.of(), "Owns the customer data services."),
                null);
        storeCollectedThenRated(
                "b1",
                "Senior Java Developer",
                rail,
                LocalDate.of(2026, 11, 15),
                scoredWithExampleWeights(List.of(2, 3, 4), List.of(5), "Rail signalling backend; recent layoffs."),
                null);
        Vacancy javaEngineer = storeCollectedThenRated(
                "b2",
                "Java Engineer",
                mobility,
                LocalDate.of(2026, 11, 12),
                scoredWithExampleWeights(List.of(2), List.of(), "Office days are not stated."),
                null,
                Mark.of("office"),
                Mark.other("Start date not stated"));
        storeCollectedThenRated(
                "c1",
                "Full-stack Engineer",
                consulting,
                LocalDate.of(2026, 11, 13),
                withMinusQuotes(
                        scoredWithExampleWeights(List.of(2), List.of(2, 4), "Body leasing with a large Angular share."),
                        new MinusQuote(2, "You join our client teams on site for the length of each project"),
                        new MinusQuote(4, "Half of the work is Angular and TypeScript")),
                CONSULTING_TEXT);
        storeCollectedThenRated(
                "w1",
                "Software Engineer, Infrastructure",
                bigtech,
                LocalDate.of(2026, 11, 16),
                scoredWithExampleWeights(List.of(1, 2, 3), List.of(), "Infrastructure platform; algorithm rounds."),
                null);
        Vacancy turnedDown = storeCollectedThenRated(
                "r1",
                "Java Consultant, Banking",
                consulting,
                LocalDate.of(2026, 11, 11),
                scoredWithExampleWeights(List.of(2), List.of(2), "Placed at a bank client."),
                null);
        turnedDown.reject(new RejectReason(RejectReason.OTHER, LONG_OTHER_REASON), Actor.USER, Instant.now());
        vacancies.update(turnedDown);
        storeCollectedThenFiltered(
                "f1",
                "Junior Java Developer",
                data,
                LocalDate.of(2026, 11, 14),
                JUNIOR_GERMAN_TEXT,
                FilterResultFixture.rule("level", "Junior Java Developer"),
                FilterResultFixture.rule("language", "Fliessend Deutsch (C1) ist Pflicht", "German C1"));
        storeCollectedThenFilteredByCard(
                "f2",
                "Backend Engineer (German C1)",
                rail,
                LocalDate.of(2026, 11, 9),
                FilterResultFixture.rule("language", "German C1"));
        seedPrepare(data, mobility);
        seedDuplicates(settlement, payments, leadJava, javaEngineer);
    }

    /**
     * An application the agent finished, with its note, CV, letter, CV variant and the check of its CV, and one the
     * employer took down yesterday while it was in work, so that Closed by the employer keeps it whatever day the tests
     * run.
     */
    private void seedPrepare(Company data, Company mobility) {
        Vacancy ready = storeCollectedThenRated(
                "s1",
                "Staff Software Engineer, Customer Data",
                data,
                LocalDate.of(2026, 11, 12),
                scoredWithExampleWeights(List.of(1, 2, 3), List.of(), "Technical owner of the customer data platform."),
                CUSTOMER_DATA_TEXT);
        ready.shortlist(Actor.USER, SHORTLISTED_AT);
        String cv = APPLICATIONS + "CV_Andrea_Muster.pdf";
        Preparation readyPreparation = new Preparation(
                PREPARING_AT,
                APPLICATIONS + "Aare Data.md",
                List.of(
                        new FileRef(FileRef.Kind.CV, cv),
                        new FileRef(FileRef.Kind.LETTER, APPLICATIONS + "Motivationsschreiben_Andrea_Muster.pdf"),
                        new FileRef(FileRef.Kind.OTHER, APPLICATIONS + "cv-variant.yaml")),
                CvCheckFixture.parsed()
                        .withFile(cv)
                        .withCheckedAt(PREPARED_AT)
                        .withExtractability(CvCheck.Extractability.FULL)
                        .withParseIssues(List.of("The photo is skipped."))
                        .withGaps(List.of("Kafka Streams", "Terraform", "On-call"))
                        .build());
        ready = LegacyVacancies.movedTo(
                LegacyVacancies.movedTo(
                        ready,
                        new VacancyState.Preparing(
                                new Preparation(PREPARING_AT, APPLICATIONS + "Aare Data.md", List.of())),
                        PREPARING_AT),
                new VacancyState.Prepared(readyPreparation),
                PREPARED_AT);
        vacancies.update(ready);
        Vacancy closed = storeCollectedThenRated(
                "s2",
                "Senior Backend Engineer, Ticketing",
                mobility,
                LocalDate.of(2026, 11, 10),
                scoredWithExampleWeights(List.of(2, 3), List.of(), "Ticketing backend."),
                null);
        closed.shortlist(Actor.USER, SHORTLISTED_AT);
        closed = LegacyVacancies.movedTo(
                closed, new VacancyState.Preparing(new Preparation(PREPARING_AT, null, List.of())), PREPARING_AT);
        closed.close(Instant.now().minus(Duration.ofDays(1)));
        vacancies.update(closed);
    }

    /** A merged posting with the server's entry, and a pair the server found alike and the user kept apart. */
    /**
     * Gives the brief of Helvetic Payments the pages of a search, the most a brief keeps: one with a long title and one
     * without a title among the first. The seeded brief has none, as a brief of Anthropic.
     */
    void addBriefSources() {
        Company payments = companies.findAll().stream()
                .filter(company -> company.name().equals("Helvetic Payments AG"))
                .findFirst()
                .orElseThrow();
        List<Company.WebPage> pages = Stream.concat(
                        Stream.of(
                                new Company.WebPage("https://www.example.com/helvetic-payments", "Helvetic Payments"),
                                new Company.WebPage(
                                        "https://news.example.com/payments",
                                        "Swiss card payments in 2026: which platforms the banks run, who works on them"
                                                + " and what their engineering teams write about the move to instant"
                                                + " payments"),
                                new Company.WebPage(
                                        "https://www.example.org/company-register/helvetic-payments", null)),
                        IntStream.rangeClosed(4, Brief.MAX_SOURCES)
                                .mapToObj(page -> new Company.WebPage(
                                        "https://example.com/reviews/" + page, "Employee review " + page)))
                .toList();
        companies.update(payments.withFindings(
                new Briefs(new Brief(PAYMENTS_BRIEF, CHECKED_AT, pages), null),
                payments.redFlags(),
                payments.rating(),
                payments.interviewStyle()));
    }

    /** Gives the brief of Helvetic Payments the pages and the search suggestions of a brief of Gemini. */
    void addBriefSuggestions() {
        Company payments = companies.findAll().stream()
                .filter(company -> company.name().equals("Helvetic Payments AG"))
                .findFirst()
                .orElseThrow();
        List<Company.WebPage> pages =
                List.of(new Company.WebPage("https://www.example.com/helvetic-payments", "Helvetic Payments"));
        companies.update(payments.withFindings(
                new Briefs(
                        new Brief(PAYMENTS_BRIEF, CHECKED_AT, pages, List.of(E2eModelClient.SEARCH_SUGGESTIONS)), null),
                payments.redFlags(),
                payments.rating(),
                payments.interviewStyle()));
    }

    /** The picture of a logo as the server keeps it, a PNG of 128 by 128 from the test files. */
    private void storeLogo(Company company, String file) {
        try {
            byte[] png = new ClassPathResource(file).getContentAsByteArray();
            mongo.getCollection("company_logos")
                    .insertOne(new Document("_id", company.id()).append("png", new Binary(png)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void seedDuplicates(Vacancy settlement, Company payments, Vacancy leadJava, Vacancy javaEngineer) {
        String role = "Staff Software Engineer, Payments Settlement";
        Vacancy card = vacancies.insert(Vacancy.discover(
                VacancyCardFixture.create()
                        .withSource("linkedin")
                        .withExternalId("m1")
                        .withRole(role)
                        .withCompany(payments.name())
                        .withPostedAt(LocalDate.of(2026, 11, 16))
                        .build(),
                TitleRules.empty(),
                payments.id(),
                DISCOVERED_AT.plusSeconds(3600)));
        Vacancy merged = vacancies.update(VacancyFixture.create()
                .withId(card.id())
                .withSource("linkedin")
                .withExternalId("m1")
                .withVersion(card.version())
                .withCompany(payments.id(), payments.name())
                .withRole(role)
                .withPostedAt(LocalDate.of(2026, 11, 16))
                .withDiscoveredAt(DISCOVERED_AT.plusSeconds(3600))
                .withText(PAYMENTS_TEXT + "\n\nSeniority level: Mid-Senior level")
                .merged(idOf(settlement))
                .build());
        decisions.insert(DuplicateDecisionFixture.checked()
                .withPair(idOf(merged), idOf(settlement))
                .withAt(DISCOVERED_AT.plusSeconds(3660))
                .build());
        decisions.insert(DuplicateDecisionFixture.checked()
                .withPair(idOf(javaEngineer), idOf(leadJava))
                .withVerdict(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TEXT)
                .withSignals(PairSignalsFixture.create().withContainment(0.68).withTitle(TitleMatch.COMPATIBLE))
                .withStanding(CandidateStanding.sameSite(true, CandidateStanding.Status.OPEN))
                .withAt(DISCOVERED_AT.plusSeconds(7200))
                .build());
        decisions.insert(DuplicateDecisionFixture.byUser(UserVerdict.NOT_DUPLICATE)
                .withPair(idOf(javaEngineer), idOf(leadJava))
                .withAt(DISCOVERED_AT.plusSeconds(10_800))
                .build());
    }

    private static String idOf(Vacancy vacancy) {
        return Objects.requireNonNull(vacancy.id(), "stored vacancy has no id");
    }

    /**
     * Cards whose text is not downloaded yet give the spellings their vacancies without adding rows to Review.
     * The agent's marks go through the use case, so the vacancies get their places as on a real server.
     */
    private void seedPlaces() {
        Company tannwald = companies.insert(CompanyFixture.create()
                .unsaved()
                .withName("Tannwald IT Services und Digitale Infrastruktur Ostschweiz AG")
                .build());
        Company rheintal = companies.insert(CompanyFixture.create()
                .unsaved()
                .withName("Rheintal Mechatronik AG")
                .build());
        discover("p1", "Senior Java Consultant", tannwald, "Zürich und/oder Mägenwil");
        discover("p2", "Java Consultant", tannwald, "Zürich und/oder Mägenwil");
        discover("p3", "Java Developer", rheintal, "Buchs");
        discover("p4", "Backend Developer", rheintal, "Cham");
        discover("p5", "Platform Engineer", tannwald, "Cham, Switzerland");
        discover("p6", "Software Engineer", tannwald, "Greater Zurich Area");
        discover("p7", "DevOps Engineer", tannwald, "Zürich-Oerlikon");
        discover("p8", "Java Engineer", rheintal, "Remote");
        Vacancy shownAgain = discover("p9", "Cloud Engineer", rheintal, "Wabern bei Bern");
        shownAgain.closeUnseen(UNSEEN_AT);
        shownAgain.reopenSeen(UNSEEN_AT.plus(Duration.ofDays(1)));
        vacancies.update(shownAgain);
        Vacancy unseen = discover("u1", "Embedded Developer", rheintal, null);
        unseen.closeUnseen(UNSEEN_AT);
        vacancies.update(unseen);

        PlaceStep ch = PlaceStep.country("CH");
        PlaceStep zurichRegion = PlaceStep.region("CH-ZH", "Zürich");
        PlaceStep zugRegion = PlaceStep.region("CH-ZG", "Zug");
        PlaceStep vaud = PlaceStep.region("CH-VD", "Vaud");
        List<PlaceStep> bern = List.of(ch, PlaceStep.region("CH-BE", "Bern"), PlaceStep.city("Bern"));
        List<PlaceStep> zurich = List.of(ch, zurichRegion, PlaceStep.city("Zürich"));
        mark("Bern", bern);
        mark("Stadt Bern", bern);
        mark("Zürich", zurich);
        mark("Greater Zurich Area", List.of(ch, zurichRegion));
        mark("Zürich-Oerlikon", List.of(ch, zurichRegion, PlaceStep.city("Zürich"), PlaceStep.district("Oerlikon")));
        mark("Winterthur", List.of(ch, zurichRegion, PlaceStep.city("Winterthur")));
        mark("Zug", List.of(ch, zugRegion, PlaceStep.city("Zug")));
        mark("Kanton Zug", List.of(ch, zugRegion));
        mark("Cham", List.of(ch, zugRegion, PlaceStep.city("Cham")));
        mark("Canton de Vaud", List.of(ch, vaud));
        mark("Lausanne", List.of(ch, vaud, PlaceStep.city("Lausanne")));
        mark("Cham, Switzerland", List.of(ch, PlaceStep.city("Cham")));
        mark(
                "Bern, Luzern und Zürich",
                bern,
                List.of(ch, PlaceStep.region("CH-LU", "Luzern"), PlaceStep.city("Luzern")),
                zurich);
        markPlaces.resolve(met("Remote"), new PlaceAnswer.Remote(), Actor.AGENT);
        markPlaces.resolve(met("Homeoffice (Schweiz)"), new PlaceAnswer.Remote(), Actor.AGENT);
        places.insertAlias(PlaceAliasFixture.create()
                .unsaved()
                .withRaw("Zürich und/oder Mägenwil")
                .unsure()
                .build());
        places.insertAlias(PlaceAliasFixture.create()
                .unsaved()
                .withRaw("Buchs")
                .ambiguous()
                .build());
        met("Wabern bei Bern");
    }

    private Vacancy discover(String externalId, String role, Company company, String city) {
        LocalDate postedAt = LocalDate.of(2026, 11, 17);
        Vacancy card = vacancies.insert(Vacancy.discover(
                VacancyCardFixture.create()
                        .withExternalId(externalId)
                        .withRole(role)
                        .withCompany(company.name())
                        .withCity(city)
                        .withPostedAt(postedAt)
                        .build(),
                TitleRules.empty(),
                company.id(),
                DISCOVERED_AT));
        return vacancies.update(VacancyFixture.create()
                .withId(card.id())
                .withExternalId(externalId)
                .withVersion(card.version())
                .withCompany(company.id(), company.name())
                .withRole(role)
                .withCity(city)
                .withPostedAt(postedAt)
                .withDiscoveredAt(DISCOVERED_AT)
                .discovered()
                .build());
    }

    /** Stores a spelling as the collector does when it meets one, and answers its key. */
    private String met(String raw) {
        return places.insertAlias(
                        PlaceAliasFixture.create().unsaved().withRaw(raw).build())
                .key();
    }

    @SafeVarargs
    private void mark(String raw, List<PlaceStep>... paths) {
        markPlaces.resolve(met(raw), new PlaceAnswer.Located(List.of(paths)), Actor.AGENT);
    }

    private static Rating scoredWithExampleWeights(List<Integer> plus, List<Integer> minus, String summary) {
        Rating scored = Rating.scored(
                plus, minus, summary, CriteriaFixture.create().build().score(plus, minus));
        return new Rating(
                scored.group(),
                plus,
                minus,
                summary,
                scored.score(),
                List.of(),
                List.of(),
                findings(plus, PLUS_FOUND),
                findings(minus, MINUS_FOUND));
    }

    private static List<Finding> findings(List<Integer> numbers, Map<Integer, String> words) {
        return numbers.stream().map(n -> new Finding(n, words.get(n))).toList();
    }

    private static Rating withMinusQuotes(Rating rating, MinusQuote... quotes) {
        return new Rating(
                rating.group(),
                rating.plus(),
                rating.minus(),
                rating.summary(),
                rating.score(),
                List.of(quotes),
                List.of(),
                rating.plusFound(),
                rating.minusFound());
    }

    private void storeCollectedThenFiltered(
            String externalId, String role, Company company, LocalDate postedAt, String text, RuleBreach... rules) {
        Vacancy discovered = vacancies.insert(Vacancy.discover(
                VacancyCardFixture.create()
                        .withExternalId(externalId)
                        .withRole(role)
                        .withCompany(company.name())
                        .withPostedAt(postedAt)
                        .build(),
                TitleRules.empty(),
                company.id(),
                DISCOVERED_AT));
        vacancies.update(VacancyFixture.create()
                .withId(discovered.id())
                .withExternalId(externalId)
                .withVersion(discovered.version())
                .withCompany(company.id(), company.name())
                .withRole(role)
                .withPostedAt(postedAt)
                .withDiscoveredAt(DISCOVERED_AT)
                .withText(text)
                .filteredBy(List.of(rules), 1)
                .build());
    }

    private void storeCollectedThenFilteredByCard(
            String externalId, String role, Company company, LocalDate postedAt, RuleBreach rule) {
        Vacancy discovered = vacancies.insert(Vacancy.discover(
                VacancyCardFixture.create()
                        .withExternalId(externalId)
                        .withRole(role)
                        .withCompany(company.name())
                        .withPostedAt(postedAt)
                        .build(),
                new TitleRules(List.of("engineer"), List.of(), List.of()),
                company.id(),
                DISCOVERED_AT));
        discovered.rejectByCard(
                List.of(rule),
                CriteriaFixture.create().firstVersion(DISCOVERED_AT),
                CityPlaces.UNRECOGNISED,
                DISCOVERED_AT.plusSeconds(60));
        vacancies.update(discovered);
    }

    private Vacancy storeCollectedThenRated(
            String externalId,
            String role,
            Company company,
            LocalDate postedAt,
            Rating rating,
            @Nullable String text,
            Mark... marks) {
        return storeCollectedThenRated(Attrs.NONE, externalId, role, company, postedAt, rating, text, marks);
    }

    private Vacancy storeCollectedThenRated(
            Attrs attrs,
            String externalId,
            String role,
            Company company,
            LocalDate postedAt,
            Rating rating,
            @Nullable String text,
            Mark... marks) {
        String name = company.name();
        Vacancy discovered = vacancies.insert(Vacancy.discover(
                VacancyCardFixture.create()
                        .withExternalId(externalId)
                        .withRole(role)
                        .withCompany(name)
                        .withPostedAt(postedAt)
                        .build(),
                TitleRules.empty(),
                company.id(),
                DISCOVERED_AT));
        VacancyFixture fixture = VacancyFixture.create()
                .withId(discovered.id())
                .withExternalId(externalId)
                .withVersion(discovered.version())
                .withCompany(company.id(), name)
                .withRole(role)
                .withPostedAt(postedAt)
                .withAttrs(attrs)
                .withDiscoveredAt(DISCOVERED_AT);
        if (text != null) {
            fixture.withText(text);
        }
        if (company.watched()) {
            fixture.watched();
        }
        return vacancies.update(fixture.ratedAs(rating, 1).withMarks(marks).build());
    }
}
