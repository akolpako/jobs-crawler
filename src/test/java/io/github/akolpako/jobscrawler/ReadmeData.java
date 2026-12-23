package io.github.akolpako.jobscrawler;

import io.github.akolpako.jobscrawler.application.port.in.place.ManagePlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import io.github.akolpako.jobscrawler.application.port.out.collect.RequestBudget;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.Company.Brief;
import io.github.akolpako.jobscrawler.domain.company.Company.Briefs;
import io.github.akolpako.jobscrawler.domain.company.Company.InterviewStyle;
import io.github.akolpako.jobscrawler.domain.company.Company.RedFlag;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.Finding;
import io.github.akolpako.jobscrawler.domain.evaluation.MinusQuote;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.RejectReason;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.fixture.ApplicationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FilterResultFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.IntStream;
import org.bson.Document;
import org.bson.types.Binary;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.mongodb.core.MongoOperations;

/**
 * What the pictures of the README show ({@code scripts/readme-images.sh}): a search that has gone on for a month, with
 * full lists on every screen. It is apart from {@link E2eData}, whose rows the e2e tests count, so a change for the
 * pictures breaks no test. Every company, person and text is made up. All days count back from now: the pictures read
 * as taken today, next to what the server stamps while they are taken.
 */
final class ReadmeData {

    private static final ZoneId ZURICH = ZoneId.of("Europe/Zurich");
    private static final LocalTime COLLECTED = LocalTime.of(7, 0);

    /** Hard rules of the preset left out, so that one picture holds the rules, the pluses and the minuses. */
    private static final List<String> LEFT_OUT = List.of("role", "country", "domain", "client");

    private static final String PAYMENTS_TEXT = """
            Helvetic Payments runs the instant payments of Swiss banks.

            What you will do:
            - Own the settlement services from design to production
            - Build them in Java 25, Spring Boot, Kafka and PostgreSQL
            - Offer them to the banks as REST and gRPC interfaces
            - Mentor two engineers and lead design reviews

            What we offer:
            - CHF 135,000 to 155,000 a year
            - English at work, two office days a week in Zürich""";
    private static final String CUSTOMER_DATA_TEXT = """
            Aare Data keeps the customer records of Swiss insurers.

            What you will do:
            - Own the customer data platform in Java, Spring, Kafka and PostgreSQL
            - Design its REST and gRPC interfaces with OpenAPI
            - Keep it tested with JUnit and move it to AWS with the team

            English is our working language, one office day a week in Bern.""";
    private static final String TICKETING_TEXT = """
            Mittelland Mobility sells the tickets of forty bus and train lines.

            What you will do:
            - Set the technical direction of the ticketing platform
            - Build its services in Kotlin and Spring
            - Keep the sale running for three million passengers a month

            English at work, two office days a week in Bern.""";
    private static final String RAIL_TEXT = """
            Alpine Rail Systems builds the software that keeps trains apart.

            What you will do:
            - Develop the dispatching backend in Java and Spring
            - Work with the operators of four railways

            English at work, two office days a week in Bern.""";
    private static final String CONSULTING_TEXT = """
            Lakeside Consulting places engineers with banks and insurers.

            Your profile:
            - You join our client teams on site for the length of each project
            - Half of the work is Angular and TypeScript
            - Java and Spring Boot for the services behind it""";
    private static final String JUNIOR_TEXT = """
            Aare Data AG sucht Verstärkung für das Kundendaten-Team in Bern.

            Dein Profil:
            - Erste Erfahrung mit Java und Spring Boot, gerne als Berufseinstieg
            - Fliessend Deutsch (C1) ist Pflicht
            - Freude an sauberem Code""";

    private static final Map<Integer, String> MINUS_FOUND = Map.of(
            2, "Client placements",
            3, "Three office days",
            4, "Half Angular",
            5, "Recent layoffs");

    private final E2eData data;
    private final MongoOperations mongo;
    private final Stores stores;
    private final Places places;

    ReadmeData(E2eData data, MongoOperations mongo, Stores stores, Places places) {
        this.data = data;
        this.mongo = mongo;
        this.stores = stores;
        this.places = places;
    }

    record Stores(
            VacancyRepository vacancies,
            CompanyRepository companies,
            ApplicationRepository applications,
            SourceConfigRepository sources,
            RunRepository runs,
            RequestBudget budget) {}

    /** Where a spelling of a place is stored, and the use case that marks it. */
    record Places(PlaceRepository aliases, ManagePlacesUseCase marks) {}

    /** The card of a vacancy posted {@code daysAgo} days ago. */
    private record Posting(String source, String role, Company company, String city, int daysAgo) {

        private String externalId() {
            return role.toLowerCase(Locale.ROOT).replaceAll("[^a-z]+", "-") + "-" + daysAgo;
        }

        private LocalDate day() {
            return today().minusDays(daysAgo);
        }

        private Instant collectedAt() {
            return day().atTime(COLLECTED).atZone(ZURICH).toInstant();
        }
    }

    void reset() {
        data.resetWith(this::seed);
    }

    private void seed() {
        stores.sources().findAll().stream()
                .filter(source -> List.of("jobsch", "swissdevjobs", "linkedin").contains(source.id()))
                .forEach(this::switchOn);
        mongo.getCollection("sources").deleteOne(new Document("_id", "careers"));
        mongo.getCollection("criteria")
                .updateMany(
                        new Document(),
                        new Document(
                                "$pull",
                                new Document("hardRules", new Document("key", new Document("$in", LEFT_OUT)))));
        Company payments = company(
                CompanyFixture.create()
                        .withName("Helvetic Payments AG")
                        .withInterviewStyle(InterviewStyle.PRACTICAL)
                        .withRating(4.1, 86, "kununu")
                        .withBrief(brief("Instant payment processor owned by Swiss banks, about 900 people.")),
                "readme-payments");
        Company mobility = company(
                CompanyFixture.create()
                        .withName("Mittelland Mobility AG")
                        .withBrief(brief("Ticketing for buses and trains, 300 people.")),
                "readme-mobility");
        Company customers = company(
                CompanyFixture.create()
                        .withName("Aare Data AG")
                        .withInterviewStyle(InterviewStyle.PRACTICAL)
                        .withRating(4.4, 31, "kununu")
                        .withBrief(brief("Customer data platform for insurers, 120 people.")),
                "readme-data");
        Company rail = company(
                CompanyFixture.create()
                        .withName("Alpine Rail Systems AG")
                        .withBrief(brief("Dispatching software for railways, 700 people."))
                        .withRedFlags(new RedFlag(
                                "Cut 120 jobs in engineering",
                                "https://example.com/alpine-rail",
                                YearMonth.now(ZURICH).minusMonths(2))),
                "readme-rail");
        Company bank = plainCompany("Hasli Bank AG");
        Company insurer = plainCompany("Seeland Versicherung");
        Company systems = plainCompany("Brunnmatt Systems AG");
        Company studio = plainCompany("Bachtel Digital");
        Company consulting = plainCompany("Lakeside Consulting GmbH");

        rated(
                new Posting("jobsch", "Senior Backend Engineer, Payments", payments, "Zürich", 0),
                new Attrs(135_000, 155_000, "CHF", null, "Hybrid", null),
                rating(Map.of(1, "Owns settlement", 2, "Java, Spring, Kafka", 3, "Payments", 5, "CHF 135–155k")),
                PAYMENTS_TEXT);
        rated(
                new Posting("linkedin", "Staff Engineer, Ticketing Platform", mobility, "Bern", 1),
                Attrs.NONE,
                rating(Map.of(1, "Staff scope", 2, "Kotlin, Spring", 3, "Used by millions", 4, "Own product")),
                TICKETING_TEXT);
        rated(
                new Posting("swissdevjobs", "Senior Java Engineer, Claims", insurer, "Zürich", 1),
                rating(Map.of(1, "Leads design", 2, "Java, Spring", 4, "Own product")));
        rated(
                new Posting("jobsch", "Lead Backend Engineer", systems, "Basel", 2),
                rating(Map.of(1, "Leads the team", 2, "Java, Kafka", 3, "Regulated domain")));
        rated(
                new Posting("linkedin", "Software Engineer, Core Banking", bank, "Zürich", 3),
                rating(Map.of(1, "Owns two services", 2, "Java, Spring", 3, "Core banking")));
        rated(
                new Posting("swissdevjobs", "Kotlin Engineer, Mobile Backend", studio, "Winterthur", 4),
                rating(Map.of(1, "Mentors juniors", 2, "Kotlin, Spring", 4, "Own product")));

        rated(
                new Posting("jobsch", "Senior Java Developer", rail, "Bern", 1),
                Attrs.NONE,
                rating(Map.of(2, "Java, Spring", 3, "Rail safety", 4, "Own product"), 5),
                RAIL_TEXT);
        rated(
                new Posting("linkedin", "Java Engineer", bank, "Zürich", 2),
                rating(Map.of(2, "Java, Spring")),
                Mark.of("office"));
        rated(
                new Posting("jobsch", "Backend Developer", insurer, "Bern", 3),
                rating(Map.of(2, "Java", 3, "Insurance"), 3));
        rated(
                new Posting("swissdevjobs", "Full-stack Engineer", studio, "Zürich", 5),
                rating(Map.of(2, "Java, Spring", 4, "Own product"), 4));
        rated(
                new Posting("linkedin", "Java Consultant, Banking", consulting, "Zürich", 2),
                Attrs.NONE,
                withQuotes(
                        rating(Map.of(2, "Java, Spring"), 2, 4),
                        new MinusQuote(2, "You join our client teams on site for the length of each project"),
                        new MinusQuote(4, "Half of the work is Angular and TypeScript")),
                CONSULTING_TEXT);

        filtered(
                new Posting("jobsch", "Java Developer, Kundendaten", customers, "Bern", 0),
                JUNIOR_TEXT,
                FilterResultFixture.rule("level", "gerne als Berufseinstieg", "Entry level"),
                FilterResultFixture.rule("language", "Fliessend Deutsch (C1) ist Pflicht", "German C1"));
        filtered(
                new Posting("linkedin", "Java Engineer, Payroll", systems, "Basel", 1),
                "You will spend four days a week in our Basel office.\n\nJava and Spring on a payroll product.",
                FilterResultFixture.rule("office", "four days a week in our Basel office", "Four office days"));
        filtered(
                new Posting("swissdevjobs", "Backend Engineer, Claims Portal", insurer, "Bern", 2),
                "French at C1 is required to talk to our offices.\n\nJava, Spring and PostgreSQL.",
                FilterResultFixture.rule("language", "French at C1 is required", "French C1"));
        filtered(
                new Posting("jobsch", "Java Engineer, Migration", consulting, "Zürich", 2),
                "A contract of six months, freelance or temporary.\n\nJava and Oracle.",
                FilterResultFixture.rule("employment", "freelance or temporary", "Six-month contract"));
        filtered(
                new Posting("linkedin", "Software Engineer, Controllers", rail, "Bern", 3),
                "Three office days a week in Bern, close to the test track.\n\nJava for the controllers.",
                FilterResultFixture.rule("office", "Three office days a week in Bern", "Three office days"));

        shortlisted(
                rated(
                        new Posting("jobsch", "Senior Java Engineer", customers, "Bern", 2),
                        new Attrs(125_000, 140_000, "CHF", null, "Hybrid", null),
                        rating(Map.of(
                                1,
                                "Owns the platform",
                                2,
                                "Java, Spring, Kafka",
                                3,
                                "Customer data",
                                4,
                                "Own product")),
                        CUSTOMER_DATA_TEXT),
                1);
        shortlisted(
                rated(
                        new Posting("linkedin", "Senior Kotlin Engineer", mobility, "Bern", 4),
                        rating(Map.of(1, "Owns two services", 2, "Kotlin, Spring", 3, "Used by millions"))),
                2);

        turnedDown(
                new Posting("jobsch", "Java Consultant", consulting, "Bern", 5),
                minus(2, "Consulting or body leasing"));
        turnedDown(
                new Posting("linkedin", "Java Engineer, Insurance", consulting, "Zürich", 8),
                minus(2, "Consulting or body leasing"));
        turnedDown(
                new Posting("linkedin", "Senior Consultant, Java", consulting, "Basel", 12),
                minus(2, "Consulting or body leasing"));
        turnedDown(
                new Posting("jobsch", "Web Engineer, Java and Angular", studio, "Zürich", 9),
                minus(4, "Frontend share"));
        turnedDown(new Posting("swissdevjobs", "Full-stack Developer", bank, "Zürich", 15), minus(4, "Frontend share"));
        turnedDown(
                new Posting("jobsch", "Java Developer, Archive", insurer, "Bern", 11),
                new RejectReason("office", "Office"));

        applied(new Posting("jobsch", "Senior Software Engineer, Billing", systems, "Basel", 8), 6);
        applied(
                new Posting("linkedin", "Lead Java Engineer", payments, "Zürich", 16),
                14,
                new ApplicationEvent.StatusChange(
                        today().minusDays(5), ApplicationStatus.INTERVIEW, "Call with the team lead"),
                new ApplicationEvent.Note(today().minusDays(2), "Second interview on site"));
        applied(new Posting("swissdevjobs", "Backend Engineer, Timetables", rail, "Bern", 21), 18);
        applied(
                new Posting("jobsch", "Senior Java Engineer, Lending", bank, "Zürich", 26),
                24,
                new ApplicationEvent.StatusChange(today().minusDays(9), ApplicationStatus.OFFER, null));
        applied(
                new Posting("linkedin", "Java Engineer, Pensions", insurer, "Bern", 29),
                27,
                new ApplicationEvent.StatusChange(
                        today().minusDays(17), ApplicationStatus.REJECTED, "Filled internally"));

        mark("Zürich", PlaceStep.region("CH-ZH", "Zürich"), PlaceStep.city("Zürich"));
        mark("Winterthur", PlaceStep.region("CH-ZH", "Zürich"), PlaceStep.city("Winterthur"));
        mark("Bern", PlaceStep.region("CH-BE", "Bern"), PlaceStep.city("Bern"));
        mark("Basel", PlaceStep.region("CH-BS", "Basel-Stadt"), PlaceStep.city("Basel"));
        collectedToday();
    }

    private void switchOn(SourceConfig source) {
        stores.sources().save(source.withEnabled(true));
    }

    private Company plainCompany(String name) {
        return stores.companies()
                .insert(CompanyFixture.create().unsaved().withName(name).build());
    }

    private Company company(CompanyFixture fixture, String logo) {
        String from = "https://www.example.com/" + logo + ".png";
        Company stored = stores.companies()
                .insert(fixture.unsaved()
                        .withLogoStored(from, Instant.now().minus(Duration.ofDays(20)))
                        .build());
        try {
            byte[] png = new ClassPathResource("logos/" + logo + "-128.png").getContentAsByteArray();
            mongo.getCollection("company_logos")
                    .insertOne(new Document("_id", stored.id()).append("png", new Binary(png)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return stored;
    }

    private static Briefs brief(String text) {
        return new Briefs(new Brief(text, today().minusDays(10)), null);
    }

    private void mark(String city, PlaceStep region, PlaceStep place) {
        String key = places.aliases()
                .insertAlias(PlaceAliasFixture.create().unsaved().withRaw(city).build())
                .key();
        places.marks()
                .resolve(
                        key,
                        new PlaceAnswer.Located(List.of(List.of(PlaceStep.country("CH"), region, place))),
                        Actor.AGENT);
    }

    private Vacancy rated(Posting posting, Rating rating, Mark... marks) {
        return stores.vacancies()
                .update(discovered(posting)
                        .withText("Java and Spring on a product of our own. English at work.")
                        .ratedAs(rating, 1)
                        .withMarks(marks)
                        .build());
    }

    private Vacancy rated(Posting posting, Attrs attrs, Rating rating, String text) {
        return stores.vacancies()
                .update(discovered(posting)
                        .withAttrs(attrs)
                        .withText(text)
                        .ratedAs(rating, 1)
                        .build());
    }

    private void filtered(Posting posting, String text, RuleBreach... rules) {
        stores.vacancies()
                .update(discovered(posting)
                        .withText(text)
                        .filteredBy(List.of(rules), 1)
                        .build());
    }

    private void shortlisted(Vacancy vacancy, int daysAgo) {
        vacancy.shortlist(Actor.USER, Instant.now().minus(Duration.ofDays(daysAgo)));
        stores.vacancies().update(vacancy);
    }

    private void turnedDown(Posting posting, RejectReason reason) {
        Vacancy vacancy = rated(posting, rating(Map.of(2, "Java, Spring"), 2));
        vacancy.reject(reason, Actor.USER, posting.collectedAt().plus(Duration.ofHours(3)));
        stores.vacancies().update(vacancy);
    }

    private void applied(Posting posting, int daysAgo, ApplicationEvent... events) {
        Instant sentAt = Instant.now().minus(Duration.ofDays(daysAgo));
        Vacancy vacancy = rated(posting, rating(Map.of(1, "Owns two services", 2, "Java, Spring", 4, "Own product")));
        vacancy.shortlist(Actor.USER, sentAt.minus(Duration.ofHours(2)));
        vacancy.markApplied(Actor.USER, sentAt);
        stores.vacancies().update(vacancy);
        stores.applications()
                .insert(ApplicationFixture.create()
                        .withCompany(posting.company().name())
                        .withCompanyId(idOf(posting.company().id()))
                        .withRole(posting.role())
                        .withVacancyId(idOf(vacancy.id()))
                        .withLink("https://www.example.com/" + posting.externalId())
                        .withAppliedAt(today().minusDays(daysAgo))
                        .withEvents(events)
                        .build());
    }

    private VacancyFixture discovered(Posting posting) {
        Company company = posting.company();
        Vacancy card = stores.vacancies()
                .insert(Vacancy.discover(
                        VacancyCardFixture.create()
                                .withSource(posting.source())
                                .withExternalId(posting.externalId())
                                .withRole(posting.role())
                                .withCompany(company.name())
                                .withCity(posting.city())
                                .withPostedAt(posting.day())
                                .build(),
                        TitleRules.empty(),
                        company.id(),
                        posting.collectedAt()));
        return VacancyFixture.create()
                .withId(idOf(card.id()))
                .withVersion(card.version())
                .withSource(posting.source())
                .withExternalId(posting.externalId())
                .withRole(posting.role())
                .withCompany(company.id(), company.name())
                .withCity(posting.city())
                .withPostedAt(posting.day())
                .withDiscoveredAt(posting.collectedAt())
                .withEvaluatedAt(posting.collectedAt().plus(Duration.ofHours(1)));
    }

    private void collectedToday() {
        Instant start = today().atTime(COLLECTED).atZone(ZURICH).toInstant();
        collected("jobsch", start, new RunCounters(124, 4, 1, 3, 3, 41, 0, 2, 0, 0, null));
        collected("swissdevjobs", start.plusSeconds(200), new RunCounters(46, 2, 1, 1, 1, 12, 0, 1, 0, 0, null));
        collected("linkedin", start.plusSeconds(260), new RunCounters(60, 3, 0, 3, 3, 16, 0, 3, 0, 0, null));
    }

    private void collected(String source, Instant at, RunCounters counters) {
        stores.budget().reserve(source, today(), counters.requests(), counters.requests());
        stores.runs()
                .insert(RunFixture.collect()
                        .withSource(source)
                        .withLaunchId("readme-scheduled")
                        .withTrigger(RunTrigger.SCHEDULE)
                        .startedAt(at)
                        .withCounters(counters)
                        .succeededAt(at.plusSeconds(55))
                        .build());
    }

    private static Rating rating(Map<Integer, String> plusFound, int... minus) {
        List<Integer> pluses = plusFound.keySet().stream().sorted().toList();
        List<Integer> minuses = IntStream.of(minus).boxed().toList();
        String summary = "Backend work on a product.";
        Rating scored = Rating.scored(
                pluses, minuses, summary, CriteriaFixture.create().build().score(pluses, minuses));
        return new Rating(
                scored.group(),
                pluses,
                minuses,
                summary,
                scored.score(),
                List.of(),
                List.of(),
                findings(pluses, plusFound),
                findings(minuses, MINUS_FOUND));
    }

    private static Rating withQuotes(Rating rating, MinusQuote... quotes) {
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

    private static List<Finding> findings(List<Integer> numbers, Map<Integer, String> words) {
        return numbers.stream().map(n -> new Finding(n, words.get(n))).toList();
    }

    private static RejectReason minus(int n, String label) {
        return new RejectReason(RejectReason.minusKey(n), label);
    }

    private static LocalDate today() {
        return LocalDate.now(ZURICH);
    }

    private static String idOf(String id) {
        return Objects.requireNonNull(id, "stored without an id");
    }
}
