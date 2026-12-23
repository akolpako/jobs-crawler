package io.github.akolpako.jobscrawler.application.collect;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.ForwardingDuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.application.fake.StoredVacancies;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.out.duplicate.DuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.duplicate.CandidateStanding;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.PairDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.PairRule;
import io.github.akolpako.jobscrawler.domain.duplicate.PairVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class CollectServiceDuplicatesTest extends CollectHarness {

    private static final String POSTING = """
            We build the payment platform that banks across Switzerland use every day to move money between their \
            customers. Our team of twelve engineers designs, writes and runs services in Java and Spring Boot on \
            Kubernetes, with Kafka between them and PostgreSQL behind them. As a senior engineer you design new \
            services together with the product owner, review the code of your colleagues, coach two younger \
            engineers and take your share of the on-call duty one week in six. You know Java and Spring well, you \
            have run services in production for several years and you care about tests, clean interfaces and \
            readable code. German is a plus, English is a must. We offer a hybrid model with two days in the office \
            in Bern, five weeks of holidays, a budget for conferences and training, and a pension fund above the \
            legal minimum. Send us your CV and a few lines about a system you are proud of.""";
    private static final String OTHER_POSTING = """
            Unser Team entwickelt seit vielen Jahren die Software für die Logistik eines grossen Onlinehändlers in \
            der Schweiz. Täglich verlassen tausende Pakete unsere Lager, und jedes davon läuft durch Systeme, die \
            wir selbst bauen und betreiben. Du arbeitest in einem kleinen Team mit kurzen Wegen, besprichst neue \
            Funktionen direkt mit den Leuten im Lager und bringst deine Ideen in die Planung ein. Wir setzen auf \
            moderne Werkzeuge, automatisierte Tests und regelmässige Auslieferungen mehrmals pro Woche. Du bringst \
            mehrere Jahre Erfahrung in der Entwicklung mit, arbeitest gerne selbständig und übernimmst \
            Verantwortung für deine Arbeit von der Idee bis zum Betrieb. Gute Deutschkenntnisse sind nötig, \
            Englisch ist von Vorteil. Wir bieten flexible Arbeitszeiten, die Möglichkeit für Homeoffice, \
            Weiterbildung und ein motiviertes Team, das sich auf dich freut. Bewirb dich jetzt mit deinen \
            Unterlagen über unser Portal.""";
    private static final String SHORT_POSTING = "Java engineer for payments. Apply now.";
    private static final String OTHER_SHORT_POSTING = "Join our payments team. We look forward to hearing from you.";
    private static final String REFERENCE_POSTING = "Java engineer for payments. Job ID: 4711.";
    private static final String OTHER_REFERENCE_POSTING = "Join our payments team. Job ID: 4711.";
    private static final String ROLE = "Senior Software Engineer";
    private static final String OTHER_ROLE = "Java Architect";
    private static final String JUNIOR_ROLE = "Junior Software Engineer";
    private static final String BROADER_ROLE = "Software Engineer";
    private static final String LEAD_ROLE = "Lead Senior Software Engineer";

    private String companyId = "";

    @BeforeEach
    void storeCompanyAndPlaces() {
        Company company = companies.insert(
                CompanyFixture.create().unsaved().withName("Example AG").build());
        companyId = Objects.requireNonNull(company.id());
        places.insertAlias(PlaceAliasFixture.create()
                .unsaved()
                .withRaw("Bern")
                .resolved("place-bern")
                .build());
        places.insertAlias(PlaceAliasFixture.create()
                .unsaved()
                .withRaw("Zug")
                .resolved("place-zug")
                .build());
        places.insertAlias(PlaceAliasFixture.create()
                .unsaved()
                .withRaw("Opportunity")
                .noPlace()
                .build());
    }

    static Stream<Scenario> everyVerdictAndRule() {
        return Stream.of(
                Scenario.otherSite("one vacancy on two sites").expect(PairVerdict.MERGED, PairRule.STRONG_TEXT),
                Scenario.otherSite("one reference number")
                        .withTexts(REFERENCE_POSTING, OTHER_REFERENCE_POSTING)
                        .expect(PairVerdict.MERGED, PairRule.STRONG_REFERENCE),
                Scenario.sameSite("rejected and posted again")
                        .withStatus(VacancyStatus.REJECTED)
                        .expect(PairVerdict.MERGED_HIDDEN, PairRule.STRONG_TEXT),
                Scenario.otherSite("closed and posted elsewhere")
                        .withStatus(VacancyStatus.CLOSED)
                        .expect(PairVerdict.REPOSTED, PairRule.STRONG_TEXT),
                Scenario.sameSite("hired twice").listed().expect(PairVerdict.PARALLEL, PairRule.STRONG_TEXT),
                Scenario.sameSite("one text for two roles")
                        .listed()
                        .withRole(OTHER_ROLE)
                        .expect(PairVerdict.PARALLEL, PairRule.SIMILAR_TEXT),
                Scenario.sameSite("one text for two cities")
                        .listed()
                        .withCity("Zug")
                        .expect(PairVerdict.PARALLEL, PairRule.PARALLEL_PLACE),
                Scenario.sameSite("one text for two levels")
                        .listed()
                        .withRole(JUNIOR_ROLE)
                        .expect(PairVerdict.PARALLEL, PairRule.PARALLEL_VETO),
                Scenario.otherSite("one text under another title")
                        .withRole(OTHER_ROLE)
                        .expect(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TEXT),
                Scenario.otherSite("one title in another language")
                        .withTexts(OTHER_POSTING, POSTING)
                        .expect(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TITLE),
                Scenario.sameSite("one title rewritten on one site")
                        .withTexts(OTHER_POSTING, POSTING)
                        .expect(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TITLE),
                Scenario.otherSite("another title and text")
                        .withRole(OTHER_ROLE)
                        .withTexts(OTHER_POSTING, POSTING)
                        .expect(PairVerdict.NONE, PairRule.NONE_BELOW),
                Scenario.otherSite("short texts")
                        .withRole(BROADER_ROLE)
                        .withTexts(SHORT_POSTING, OTHER_SHORT_POSTING)
                        .expect(PairVerdict.NONE, PairRule.NONE_SHORT_TEXT),
                Scenario.sameSite("one text in another city, no longer listed")
                        .withCity("Zug")
                        .expect(PairVerdict.NONE, PairRule.NONE_PLACE),
                Scenario.sameSite("one text in a city that gets no place, no longer listed")
                        .withCity("Opportunity")
                        .expect(PairVerdict.REPOSTED, PairRule.STRONG_TEXT),
                Scenario.otherSite("another title and text in a city that gets no place")
                        .withCity("Opportunity")
                        .withRole(OTHER_ROLE)
                        .withTexts(OTHER_POSTING, POSTING)
                        .expect(PairVerdict.NONE, PairRule.NONE_BELOW),
                Scenario.sameSite("one text for another level, no longer listed")
                        .withRole(LEAD_ROLE)
                        .expect(PairVerdict.NONE, PairRule.NONE_VETO));
    }

    private Vacancy earlier(VacancyFixture fixture) {
        return StoredVacancies.store(
                vacancies, fixture.withCompany(companyId, "Example AG").withText(POSTING));
    }

    private Vacancy earlier(Scenario scenario) {
        VacancyFixture fixture = VacancyFixture.create()
                .withSource(scenario.earlierSource())
                .withRole(scenario.earlierRole())
                .withCity(scenario.earlierCity());
        fixture = scenario.earlierStatus() == VacancyStatus.NEW
                ? fixture.rated(Band.GREEN, 1)
                : fixture.decided(scenario.earlierStatus());
        return StoredVacancies.store(
                vacancies, fixture.withCompany(companyId, "Example AG").withText(scenario.earlierText()));
    }

    private void arrange(Scenario scenario) {
        Vacancy stored = earlier(scenario);
        List<VacancyCardFixture> cards = new ArrayList<>();
        if (scenario.earlierListed()) {
            cards.add(VacancyCardFixture.create().withExternalId(Objects.requireNonNull(stored.id())));
        }
        cards.add(VacancyCardFixture.create().withExternalId("b1").withRole(ROLE));
        jobsch.withPages("java", cards.stream().map(VacancyCardFixture::build).toList())
                .withText("b1", scenario.text());
    }

    private void found(String externalId, String text) {
        jobsch.withPages("java", List.of(card(externalId))).withText(externalId, text);
    }

    private Vacancy fetchedFromJobsCh() {
        return vacancies.findByStatus(VacancyStatus.FETCHED).stream()
                .filter(vacancy -> vacancy.sources().getFirst().externalId().equals("b1"))
                .findFirst()
                .orElseThrow();
    }

    private DuplicateDecision.Checked theOnlyCheck() {
        assertThat(decisions.all()).hasSize(1);
        return (DuplicateDecision.Checked) decisions.all().getFirst().call();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("everyVerdictAndRule")
    void start_pair_writesTheVerdictAndRuleToTheJournal(Scenario scenario) {
        arrange(scenario);

        serviceAt(LATER).start(CollectCommand.ALL);

        assertThat(theOnlyCheck().decision())
                .extracting(PairDecision::verdict, PairDecision::rule)
                .containsExactly(scenario.verdict(), scenario.rule());
    }

    @Nested
    class Journal {

        @Test
        void start_pair_writesTheVacancyItsPrimaryAndTheRun() {
            Vacancy swissdev =
                    earlier(VacancyFixture.create().withSource("swissdevjobs").rated(Band.GREEN, 1));
            found("b1", POSTING);

            List<String> runIds = serviceAt(LATER).start(CollectCommand.ALL);

            assertThat(decisions.all())
                    .singleElement()
                    .extracting(DuplicateDecision::at, DuplicateDecision::vacancyId, DuplicateDecision::otherId)
                    .containsExactly(LATER, mergedId(), swissdev.id());
            assertThat(theOnlyCheck())
                    .extracting(
                            DuplicateDecision.Checked::runId,
                            DuplicateDecision.Checked::standing,
                            DuplicateDecision.Checked::threshold)
                    .containsExactly(
                            runIds.getFirst(), CandidateStanding.otherSite(CandidateStanding.Status.OPEN), 0.9);
        }

        @Test
        void start_noOtherVacancyOfTheCompany_writesNothing() {
            found("b1", POSTING);

            serviceAt(LATER).start(CollectCommand.ALL);

            assertThat(decisions.all()).isEmpty();
        }

        @Test
        void start_journalDown_keepsTheMerge() {
            earlier(VacancyFixture.create().withSource("swissdevjobs").rated(Band.GREEN, 1));
            found("b1", POSTING);
            decisionsInUse = new JournalDown(decisions);

            serviceAt(LATER).start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.MERGED)).hasSize(1);
        }

        @Test
        void start_journalDown_reportsTheErrorInTheRun() {
            earlier(VacancyFixture.create().withSource("swissdevjobs").rated(Band.GREEN, 1));
            found("b1", POSTING);
            decisionsInUse = new JournalDown(decisions);

            List<String> runIds = serviceAt(LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasErrors("jobsch duplicate journal b1: the journal is down");
        }

        private String mergedId() {
            return Objects.requireNonNull(
                    vacancies.findByStatus(VacancyStatus.MERGED).getFirst().id());
        }
    }

    @Nested
    class MergedCounter {

        @Test
        void start_mergedPair_countsIt() {
            earlier(VacancyFixture.create().withSource("swissdevjobs").rated(Band.GREEN, 1));
            found("b1", POSTING);

            List<String> runIds = serviceAt(LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMerged(1);
        }

        @Test
        void start_rejectedPostedAgain_countsTheHiddenMerge() {
            earlier(VacancyFixture.create().decided(VacancyStatus.REJECTED));
            found("b1", POSTING);

            List<String> runIds = serviceAt(LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMerged(1);
        }

        @Test
        void start_linkedPair_countsNoMerge() {
            earlier(VacancyFixture.create()
                    .withSource("swissdevjobs")
                    .withRole(OTHER_ROLE)
                    .rated(Band.GREEN, 1));
            found("b1", POSTING);

            List<String> runIds = serviceAt(LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMerged(0);
        }
    }

    @Nested
    class CheckFails {

        @BeforeEach
        void candidateMergedIntoAVacancyThatIsGone() {
            earlier(VacancyFixture.create().withSource("swissdevjobs").merged("vacancy-gone"));
            found("b1", POSTING);
        }

        @Test
        void start_storesTheTextWithoutALink() {
            serviceAt(LATER).start(CollectCommand.ALL);

            VacancyAssert.assertThat(fetchedFromJobsCh()).hasText(POSTING).hasNoDuplicate();
        }

        @Test
        void start_reportsTheErrorInTheRun() {
            List<String> runIds = serviceAt(LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasErrors("jobsch duplicates b1: Unknown vacancy 'vacancy-gone'");
        }

        @Test
        void start_writesNothingToTheJournal() {
            serviceAt(LATER).start(CollectCommand.ALL);

            assertThat(decisions.all()).isEmpty();
        }
    }

    @Nested
    class SameVacancyOnAnotherSite {

        @Test
        void start_alikeText_mergesTheCardIntoTheEarlierVacancy() {
            Vacancy swissdev =
                    earlier(VacancyFixture.create().withSource("swissdevjobs").rated(Band.GREEN, 1));
            found("b1", POSTING);

            serviceAt(LATER).start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.MERGED))
                    .singleElement(VacancyAssert.VACANCY)
                    .isMergedInto(Objects.requireNonNull(swissdev.id()))
                    .hasPostings("jobsch:b1")
                    .hasText(POSTING);
        }

        @Test
        void start_alikeText_leavesTheEarlierVacancyAsItWas() {
            Vacancy swissdev = vacancies.get(
                    earlier(VacancyFixture.create().withSource("swissdevjobs").rated(Band.GREEN, 1)));
            found("b1", POSTING);

            serviceAt(LATER).start(CollectCommand.ALL);

            VacancyAssert.assertThat(vacancies.get(swissdev)).hasSameStateAs(swissdev);
        }

        @Test
        void start_alikeTextToAMergedPosting_mergesIntoItsPrimary() {
            Vacancy swissdev =
                    earlier(VacancyFixture.create().withSource("swissdevjobs").rated(Band.GREEN, 1));
            earlier(VacancyFixture.create().withSource("linkedin").merged(Objects.requireNonNull(swissdev.id())));
            found("b1", POSTING);

            serviceAt(LATER).start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.MERGED))
                    .hasSize(2)
                    .allSatisfy(vacancy -> VacancyAssert.assertThat(vacancy).isMergedInto(swissdev.id()));
        }

        @Test
        void start_alikeTextUnderTitleDressedDifferently_mergesIt() {
            earlier(VacancyFixture.create().withSource("swissdevjobs").rated(Band.GREEN, 1));
            jobsch.withPages(
                            "java",
                            List.of(VacancyCardFixture.create()
                                    .withExternalId("b1")
                                    .withRole("Senior Software Engineer (m/w/d) 80-100%")
                                    .withCity("3011 Bern")
                                    .build()))
                    .withText("b1", POSTING);

            serviceAt(LATER).start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.MERGED)).hasSize(1);
        }

        @Test
        void start_alikeText_countsTheTextFetched() {
            earlier(VacancyFixture.create().withSource("swissdevjobs").rated(Band.GREEN, 1));
            found("b1", POSTING);

            List<String> runIds = serviceAt(LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .extracting(run -> run.counters().fetched())
                    .isEqualTo(1);
        }

        @Test
        void start_sameTitleOtherText_keepsADoubtfulPair() {
            Vacancy swissdev =
                    earlier(VacancyFixture.create().withSource("swissdevjobs").rated(Band.GREEN, 1));
            found("b1", OTHER_POSTING);

            serviceAt(LATER).start(CollectCommand.ALL);

            VacancyAssert.assertThat(fetchedFromJobsCh())
                    .isDuplicateOf(Objects.requireNonNull(swissdev.id()), DuplicateLink.Kind.DOUBTFUL);
        }

        @Test
        void start_sameTitleOtherText_leavesTheEarlierVacancyAsItWas() {
            Vacancy swissdev =
                    earlier(VacancyFixture.create().withSource("swissdevjobs").rated(Band.GREEN, 1));
            found("b1", OTHER_POSTING);

            serviceAt(LATER).start(CollectCommand.ALL);

            VacancyAssert.assertThat(vacancies.get(swissdev))
                    .hasStatus(VacancyStatus.NEW)
                    .hasPostings("swissdevjobs:" + swissdev.id())
                    .hasNoDuplicate();
        }

        @Test
        void start_earlierVacancyClosed_isARepostNotAMerge() {
            Vacancy closed =
                    earlier(VacancyFixture.create().withSource("swissdevjobs").decided(VacancyStatus.CLOSED));
            found("b1", POSTING);

            serviceAt(LATER).start(CollectCommand.ALL);

            VacancyAssert.assertThat(fetchedFromJobsCh())
                    .isDuplicateOf(Objects.requireNonNull(closed.id()), DuplicateLink.Kind.REPOSTED);
        }

        @Test
        void start_hiddenEmployer_isNoDuplicate() {
            StoredVacancies.store(
                    vacancies,
                    VacancyFixture.create()
                            .withSource("swissdevjobs")
                            .withCompany(null, null)
                            .withText(POSTING)
                            .rated(Band.GREEN, 1));
            jobsch.withPages(
                            "java",
                            List.of(VacancyCardFixture.create()
                                    .withExternalId("b1")
                                    .withoutCompany()
                                    .build()))
                    .withText("b1", POSTING);

            serviceAt(LATER).start(CollectCommand.ALL);

            VacancyAssert.assertThat(fetchedFromJobsCh()).hasNoDuplicate();
        }

        @Test
        void start_otherTitleAndText_isNoDuplicate() {
            earlier(VacancyFixture.create()
                    .withSource("swissdevjobs")
                    .withRole(OTHER_ROLE)
                    .rated(Band.GREEN, 1));
            found("b1", OTHER_POSTING);

            serviceAt(LATER).start(CollectCommand.ALL);

            VacancyAssert.assertThat(fetchedFromJobsCh()).hasNoDuplicate();
        }
    }

    @Nested
    class SameSiteAnotherNumber {

        @Test
        void start_groupListedOnTheSameSiteThroughAMergedPosting_keepsAParallelVacancy() {
            Vacancy swissdev =
                    earlier(VacancyFixture.create().withSource("swissdevjobs").rated(Band.GREEN, 1));
            Vacancy merged = StoredVacancies.store(
                    vacancies,
                    VacancyFixture.create()
                            .withCompany(companyId, "Example AG")
                            .withText(POSTING + " Apply until December.")
                            .merged(Objects.requireNonNull(swissdev.id())));
            jobsch.withPages("java", List.of(card(Objects.requireNonNull(merged.id())), card("b1")))
                    .withText("b1", POSTING);

            serviceAt(LATER).start(CollectCommand.ALL);

            VacancyAssert.assertThat(fetchedFromJobsCh())
                    .isDuplicateOf(Objects.requireNonNull(swissdev.id()), DuplicateLink.Kind.PARALLEL);
        }

        @Test
        void start_rejectedVacancyPostedAgain_mergesItOutOfSight() {
            Vacancy rejected = earlier(VacancyFixture.create().decided(VacancyStatus.REJECTED));
            found("b1", POSTING);

            serviceAt(LATER).start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.MERGED))
                    .singleElement(VacancyAssert.VACANCY)
                    .isMergedInto(Objects.requireNonNull(rejected.id()))
                    .hasPostings("jobsch:b1");
        }

        @Test
        void start_appliedVacancyPostedAgain_goesOnLinkedAsRepost() {
            Vacancy applied = earlier(VacancyFixture.create().decided(VacancyStatus.APPLIED));
            found("b1", POSTING);

            serviceAt(LATER).start(CollectCommand.ALL);

            VacancyAssert.assertThat(fetchedFromJobsCh())
                    .isDuplicateOf(Objects.requireNonNull(applied.id()), DuplicateLink.Kind.REPOSTED);
        }

        @Test
        void start_bothListedAtOnce_keepsTwoParallelVacancies() {
            Vacancy first = earlier(VacancyFixture.create().rated(Band.GREEN, 1));
            jobsch.withPages("java", List.of(card(Objects.requireNonNull(first.id())), card("b1")))
                    .withText("b1", POSTING);

            serviceAt(LATER).start(CollectCommand.ALL);

            VacancyAssert.assertThat(vacancies.get(first))
                    .hasStatus(VacancyStatus.NEW)
                    .hasNoDuplicate();
            VacancyAssert.assertThat(fetchedFromJobsCh())
                    .isDuplicateOf(Objects.requireNonNull(first.id()), DuplicateLink.Kind.PARALLEL);
        }

        @Test
        void start_rejectedVacancyStillListed_keepsTheParallelOneInSight() {
            Vacancy rejected = earlier(VacancyFixture.create().decided(VacancyStatus.REJECTED));
            jobsch.withPages("java", List.of(card(Objects.requireNonNull(rejected.id())), card("b1")))
                    .withText("b1", POSTING);

            serviceAt(LATER).start(CollectCommand.ALL);

            VacancyAssert.assertThat(fetchedFromJobsCh())
                    .isDuplicateOf(Objects.requireNonNull(rejected.id()), DuplicateLink.Kind.PARALLEL);
        }

        @Test
        void start_sameTitleRewritten_keepsADoubtfulPair() {
            Vacancy rejected = earlier(VacancyFixture.create().decided(VacancyStatus.REJECTED));
            found("b1", OTHER_POSTING);

            serviceAt(LATER).start(CollectCommand.ALL);

            VacancyAssert.assertThat(fetchedFromJobsCh())
                    .isDuplicateOf(Objects.requireNonNull(rejected.id()), DuplicateLink.Kind.DOUBTFUL);
        }

        @Test
        void start_otherTitleAndText_isNoDuplicate() {
            earlier(VacancyFixture.create().withRole(OTHER_ROLE).decided(VacancyStatus.REJECTED));
            found("b1", OTHER_POSTING);

            serviceAt(LATER).start(CollectCommand.ALL);

            VacancyAssert.assertThat(fetchedFromJobsCh()).hasNoDuplicate();
        }
    }

    private static final class JournalDown extends ForwardingDuplicateDecisionRepository {

        JournalDown(DuplicateDecisionRepository delegate) {
            super(delegate);
        }

        @Override
        public void insert(DuplicateDecision decision) {
            throw new IllegalStateException("the journal is down");
        }
    }

    record Scenario(
            String name,
            String earlierSource,
            VacancyStatus earlierStatus,
            String earlierRole,
            String earlierCity,
            String earlierText,
            boolean earlierListed,
            String text,
            PairVerdict verdict,
            PairRule rule) {

        static Scenario otherSite(String name) {
            return new Scenario(
                    name,
                    "swissdevjobs",
                    VacancyStatus.NEW,
                    ROLE,
                    "Bern",
                    POSTING,
                    false,
                    POSTING,
                    PairVerdict.NONE,
                    PairRule.NONE_BELOW);
        }

        static Scenario sameSite(String name) {
            return new Scenario(
                    name,
                    "jobsch",
                    VacancyStatus.NEW,
                    ROLE,
                    "Bern",
                    POSTING,
                    false,
                    POSTING,
                    PairVerdict.NONE,
                    PairRule.NONE_BELOW);
        }

        Scenario withStatus(VacancyStatus status) {
            return new Scenario(
                    name,
                    earlierSource,
                    status,
                    earlierRole,
                    earlierCity,
                    earlierText,
                    earlierListed,
                    text,
                    verdict,
                    rule);
        }

        Scenario withRole(String role) {
            return new Scenario(
                    name,
                    earlierSource,
                    earlierStatus,
                    role,
                    earlierCity,
                    earlierText,
                    earlierListed,
                    text,
                    verdict,
                    rule);
        }

        Scenario withCity(String city) {
            return new Scenario(
                    name,
                    earlierSource,
                    earlierStatus,
                    earlierRole,
                    city,
                    earlierText,
                    earlierListed,
                    text,
                    verdict,
                    rule);
        }

        Scenario withTexts(String newText, String earlier) {
            return new Scenario(
                    name,
                    earlierSource,
                    earlierStatus,
                    earlierRole,
                    earlierCity,
                    earlier,
                    earlierListed,
                    newText,
                    verdict,
                    rule);
        }

        Scenario listed() {
            return new Scenario(
                    name,
                    earlierSource,
                    earlierStatus,
                    earlierRole,
                    earlierCity,
                    earlierText,
                    true,
                    text,
                    verdict,
                    rule);
        }

        Scenario expect(PairVerdict expectedVerdict, PairRule expectedRule) {
            return new Scenario(
                    name,
                    earlierSource,
                    earlierStatus,
                    earlierRole,
                    earlierCity,
                    earlierText,
                    earlierListed,
                    text,
                    expectedVerdict,
                    expectedRule);
        }

        @Override
        public String toString() {
            return name;
        }
    }
}
