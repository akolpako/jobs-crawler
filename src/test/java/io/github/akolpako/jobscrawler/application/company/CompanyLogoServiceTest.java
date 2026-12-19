package io.github.akolpako.jobscrawler.application.company;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeCompanyLogoStore;
import io.github.akolpako.jobscrawler.application.fake.FakeCompanyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeHomePageReader;
import io.github.akolpako.jobscrawler.application.fake.FakeLogoDownloader;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.company.LogoHint;
import io.github.akolpako.jobscrawler.application.port.in.company.LogoOutcome;
import io.github.akolpako.jobscrawler.application.port.in.company.UnknownCompanyException;
import io.github.akolpako.jobscrawler.application.port.out.company.LogoPng;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.CompanyLogo;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class CompanyLogoServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-27T07:00:00Z");
    private static final Instant EARLIER = Instant.parse("2026-11-20T07:00:00Z");
    private static final String POSTING_LOGO = "https://media.licdn.com/dms/image/v2/a/company-logo_100_100/example";
    private static final String OTHER_POSTING_LOGO = "https://media.jobs.ch/images/example";
    private static final String AGENT_LOGO = "https://example.com/apple-touch-icon-180.png";
    private static final String TOUCH_ICON = "https://example.com/apple-touch-icon.png";
    private static final String WEBSITE = "https://example.com";
    private static final String PAGE_ICON = "https://example.com/static/apple-touch-icon-180x180.png";
    private static final String FAVICON = "https://example.com/favicon.ico";
    private static final String NO_ICON_DECLARED =
            WEBSITE + ": the page declares no apple-touch-icon and no icon the server takes";
    private static final String OLD_NO_ICON_DECLARED =
            WEBSITE + ": the page declares no apple-touch-icon and no icon of 32 pixels or more";
    private static final String TOUCH_ICON_MISSING = TOUCH_ICON + ": " + TOUCH_ICON + " answered HTTP 404";
    private static final String FAVICON_MISSING = FAVICON + ": " + FAVICON + " answered HTTP 404";

    private final FakeCompanyRepository companies = new FakeCompanyRepository();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeCompanyLogoStore logos = new FakeCompanyLogoStore();
    private final FakeLogoDownloader downloader = new FakeLogoDownloader();
    private final FakeHomePageReader pages = new FakeHomePageReader();
    private final List<Duration> sleeps = new ArrayList<>();
    private final CompanyLogoService service = new CompanyLogoService(
            new LogoStores(companies, vacancies, logos),
            downloader,
            pages,
            new PipelineClock(new FakeSettingsRepository(), new MutableClock(NOW)),
            sleeps::add);

    private Company company(CompanyFixture fixture) {
        return companies.insert(fixture.unsaved().build());
    }

    private Company company() {
        return company(CompanyFixture.create());
    }

    private VacancyFixture cardOf(Company company, String externalId) {
        return VacancyFixture.create().withIdAndSource(externalId).withCompany(company.id(), company.name());
    }

    private void postingOf(Company company, String externalId, String logo) {
        store(vacancies, cardOf(company, externalId).withLogoUrl(logo).fetched());
    }

    private CompanyLogo logoOf(Company company) {
        return companies.findById(company.id()).orElseThrow().logo();
    }

    @Nested
    class FromPostings {

        @Test
        void fetchFromPostings_linkGivesAPicture_storesItWithTheCompany() throws InterruptedException {
            Company company = company();
            postingOf(company, "a1", POSTING_LOGO);
            downloader.withPicture(POSTING_LOGO);

            service.fetchFromPostings();

            assertThat(logos.find(company.id())).contains(FakeLogoDownloader.PICTURE);
            assertThat(logoOf(company)).isEqualTo(new CompanyLogo.Stored(POSTING_LOGO, NOW));
        }

        @Test
        void fetchFromPostings_linkRefused_keepsTheReason() throws InterruptedException {
            Company company = company();
            postingOf(company, "a1", POSTING_LOGO);

            service.fetchFromPostings();

            assertThat(logoOf(company))
                    .isEqualTo(new CompanyLogo.Refused(
                            POSTING_LOGO, POSTING_LOGO + ": " + POSTING_LOGO + " answered HTTP 404", NOW));
        }

        @Test
        void fetchFromPostings_linkRefusedBefore_isNotAskedAgain() throws InterruptedException {
            Company company = company();
            postingOf(company, "a1", POSTING_LOGO);
            service.fetchFromPostings();

            service.fetchFromPostings();

            assertThat(downloader.asked()).containsExactly(POSTING_LOGO);
        }

        @Test
        void fetchFromPostings_linkFailingForAWhile_isAskedThreeTimesInAll() throws InterruptedException {
            Company company = company();
            postingOf(company, "a1", POSTING_LOGO);
            downloader.withTemporaryFailure(POSTING_LOGO);

            fetchFourTimes();

            assertThat(downloader.asked()).containsExactly(POSTING_LOGO, POSTING_LOGO, POSTING_LOGO);
            assertThat(logoOf(company))
                    .isEqualTo(new CompanyLogo.Refused(
                            POSTING_LOGO, POSTING_LOGO + ": " + POSTING_LOGO + " answered HTTP 503", NOW, true, 3));
        }

        @Test
        void fetchFromPostings_linkFailingForAWhileThenAnswering_storesTheLogo() throws InterruptedException {
            Company company = company();
            postingOf(company, "a1", POSTING_LOGO);
            downloader.withTemporaryFailure(POSTING_LOGO);
            service.fetchFromPostings();
            downloader.withPicture(POSTING_LOGO);

            service.fetchFromPostings();

            assertThat(logoOf(company)).isEqualTo(new CompanyLogo.Stored(POSTING_LOGO, NOW));
        }

        private void fetchFourTimes() throws InterruptedException {
            service.fetchFromPostings();
            service.fetchFromPostings();
            service.fetchFromPostings();
            service.fetchFromPostings();
        }

        @Test
        void fetchFromPostings_newLinkAfterARefusal_isAsked() throws InterruptedException {
            Company company = company(CompanyFixture.create().withLogoRefused(POSTING_LOGO, "answered 404", EARLIER));
            postingOf(company, "a1", OTHER_POSTING_LOGO);

            service.fetchFromPostings();

            assertThat(downloader.asked()).containsExactly(OTHER_POSTING_LOGO);
        }

        @Test
        void fetchFromPostings_companyWithLogo_asksNothing() throws InterruptedException {
            Company company = company(CompanyFixture.create().withLogoStored(POSTING_LOGO, EARLIER));
            postingOf(company, "a1", OTHER_POSTING_LOGO);

            service.fetchFromPostings();

            assertThat(downloader.asked()).isEmpty();
        }

        @Test
        void fetchFromPostings_companyWithoutPostingLink_asksNothing() throws InterruptedException {
            company();

            service.fetchFromPostings();

            assertThat(downloader.asked()).isEmpty();
        }

        @Test
        void fetchFromPostings_manyCompanies_asksTwentyWithAPauseBetween() throws InterruptedException {
            IntStream.rangeClosed(1, 25).forEach(this::companyWithPostingLogo);

            int tried = service.fetchFromPostings();

            assertThat(tried).isEqualTo(20);
            assertThat(sleeps).hasSize(19).containsOnly(Duration.ofSeconds(1));
        }

        @ParameterizedTest
        @MethodSource("cardsWithoutText")
        void fetchFromPostings_textNeverTaken_asksNothing(UnaryOperator<VacancyFixture> withoutText)
                throws InterruptedException {
            Company company = company();
            store(vacancies, withoutText.apply(cardOf(company, "a1").withLogoUrl(POSTING_LOGO)));

            service.fetchFromPostings();

            assertThat(downloader.asked()).isEmpty();
        }

        static Stream<Named<UnaryOperator<VacancyFixture>>> cardsWithoutText() {
            return Stream.of(
                    Named.of("waiting for its text", VacancyFixture::discovered),
                    Named.of("dropped by its title", card -> card.titleRejected("Junior")),
                    Named.of("filtered by the card check", card -> card.filteredByCard("role", "Java", 1)),
                    Named.of("of a blocked company", VacancyFixture::companyBlocked),
                    Named.of("closed before its text", VacancyFixture::closedBeforeText));
        }

        @ParameterizedTest
        @MethodSource("vacanciesThatMovedOnWithTheirText")
        void fetchFromPostings_textTakenBefore_storesTheLogo(UnaryOperator<VacancyFixture> movedOn)
                throws InterruptedException {
            Company company = company();
            store(vacancies, movedOn.apply(cardOf(company, "a1").withLogoUrl(POSTING_LOGO)));
            downloader.withPicture(POSTING_LOGO);

            service.fetchFromPostings();

            assertThat(logoOf(company)).isEqualTo(new CompanyLogo.Stored(POSTING_LOGO, NOW));
        }

        static Stream<Named<UnaryOperator<VacancyFixture>>> vacanciesThatMovedOnWithTheirText() {
            return Stream.of(
                    Named.of("filtered", card -> card.filteredBy("role", "Java", 1)),
                    Named.of("rejected", card -> card.fetched().decided(VacancyStatus.REJECTED)),
                    Named.of("merged", card -> card.merged("vacancy-2")));
        }

        @Test
        void fetchFromPostings_linkOnlyOnAnotherCardOfTheCompany_storesTheLogo() throws InterruptedException {
            Company company = company();
            store(vacancies, cardOf(company, "a1").fetched());
            store(vacancies, cardOf(company, "a2").withLogoUrl(POSTING_LOGO).discovered());
            downloader.withPicture(POSTING_LOGO);

            service.fetchFromPostings();

            assertThat(logoOf(company)).isEqualTo(new CompanyLogo.Stored(POSTING_LOGO, NOW));
        }

        @Test
        void fetchFromPostings_textsTakenAtDifferentTimes_asksTheLatestFirst() throws InterruptedException {
            textTaken(company(CompanyFixture.create().withName("Alpha AG")), "a1", POSTING_LOGO, EARLIER);
            textTaken(company(CompanyFixture.create().withName("Beta AG")), "a2", OTHER_POSTING_LOGO, NOW);

            service.fetchFromPostings();

            assertThat(downloader.asked()).containsExactly(OTHER_POSTING_LOGO, POSTING_LOGO);
        }

        private void textTaken(Company company, String externalId, String logo, Instant at) {
            store(
                    vacancies,
                    cardOf(company, externalId)
                            .withLogoUrl(logo)
                            .withDiscoveredAt(at)
                            .fetched());
        }

        @Test
        void fetchFromPostings_overTheLimit_asksTheRestNextTime() throws InterruptedException {
            IntStream.rangeClosed(1, 25).forEach(this::companyWithPostingLogo);
            service.fetchFromPostings();

            int tried = service.fetchFromPostings();

            assertThat(tried).isEqualTo(5);
            assertThat(downloader.asked()).hasSize(25).doesNotHaveDuplicates();
        }

        private void companyWithPostingLogo(int number) {
            Company company = company(CompanyFixture.create().withName("Company " + number));
            postingOf(company, "a" + number, POSTING_LOGO + number);
        }
    }

    @Nested
    class FromAgent {

        @Test
        void fromAgent_logoUrlGivesAPicture_storesIt() {
            Company company = company();
            downloader.withPicture(AGENT_LOGO);

            LogoOutcome outcome = service.fromAgent(company.id(), new LogoHint(AGENT_LOGO, "example.com"));

            assertThat(outcome).isEqualTo(new LogoOutcome.Stored(AGENT_LOGO));
            assertThat(downloader.asked()).containsExactly(AGENT_LOGO);
        }

        @Test
        void fromAgent_logoUrlRefused_takesTheTouchIconOfTheWebsite() {
            Company company = company();
            downloader.withPicture(TOUCH_ICON);

            LogoOutcome outcome = service.fromAgent(company.id(), new LogoHint(AGENT_LOGO, "example.com/about"));

            assertThat(outcome).isEqualTo(new LogoOutcome.Stored(TOUCH_ICON));
            assertThat(logoOf(company)).isEqualTo(new CompanyLogo.Stored(TOUCH_ICON, NOW));
        }

        @Test
        void fromAgent_websiteDeclaringNoIcon_readsThePageThenTriesTheTouchIconAndTheFaviconOfTheRoot() {
            Company company = company();

            service.fromAgent(company.id(), new LogoHint(null, WEBSITE));

            assertThat(pages.asked()).containsExactly(WEBSITE);
            assertThat(downloader.asked()).containsExactly(TOUCH_ICON, FAVICON);
        }

        @Test
        void fromAgent_nothingTaken_answersAndKeepsTheReasons() {
            Company company = company();
            downloader.withRefusal(AGENT_LOGO, "the file is an SVG");

            LogoOutcome outcome = service.fromAgent(company.id(), new LogoHint(AGENT_LOGO, "example.com"));

            String reasons = AGENT_LOGO + ": the file is an SVG; " + NO_ICON_DECLARED + "; " + TOUCH_ICON_MISSING + "; "
                    + FAVICON_MISSING;
            assertThat(outcome).isEqualTo(new LogoOutcome.Refused(reasons));
            assertThat(logoOf(company)).isEqualTo(new CompanyLogo.Refused(AGENT_LOGO, reasons, NOW));
        }

        @Test
        void fromAgent_linkRefusedBefore_isNotAskedAgain() {
            Company company = company(CompanyFixture.create().withLogoRefused(AGENT_LOGO, "too small", EARLIER));

            LogoOutcome outcome = service.fromAgent(company.id(), new LogoHint(AGENT_LOGO, null));

            assertThat(outcome).isEqualTo(new LogoOutcome.Refused(AGENT_LOGO + ": refused before"));
            assertThat(downloader.asked()).isEmpty();
        }

        @Test
        void fromAgent_sameHintAfterARefusal_asksNothingAgain() {
            Company company = company();
            service.fromAgent(company.id(), new LogoHint(AGENT_LOGO, "example.com"));

            LogoOutcome outcome = service.fromAgent(company.id(), new LogoHint(AGENT_LOGO, "example.com"));

            assertThat(outcome).isEqualTo(new LogoOutcome.Refused(AGENT_LOGO + ": refused before"));
            assertThat(downloader.asked()).containsExactly(AGENT_LOGO, TOUCH_ICON, FAVICON);
        }

        @Test
        void fromAgent_sameWebsiteAfterARefusal_asksNothingAgain() {
            Company company = company();
            service.fromAgent(company.id(), new LogoHint(null, "example.com"));

            service.fromAgent(company.id(), new LogoHint(null, "example.com"));

            assertThat(downloader.asked()).containsExactly(TOUCH_ICON, FAVICON);
        }

        @Test
        void fromAgent_newLogoUrlRightAfterAFinalRefusalOfTheSite_isTried() {
            Company company = company();
            service.fromAgent(company.id(), new LogoHint(null, WEBSITE));
            downloader.withPicture(AGENT_LOGO);

            LogoOutcome outcome = service.fromAgent(company.id(), new LogoHint(AGENT_LOGO, null));

            assertThat(outcome).isEqualTo(new LogoOutcome.Stored(AGENT_LOGO));
        }

        @Test
        void fromAgent_newLogoUrlRightAfterATemporaryRefusal_isTried() {
            Company company = company();
            downloader.withTemporaryFailure(AGENT_LOGO);
            service.fromAgent(company.id(), new LogoHint(AGENT_LOGO, null));
            downloader.withPicture(POSTING_LOGO);

            LogoOutcome outcome = service.fromAgent(company.id(), new LogoHint(POSTING_LOGO, null));

            assertThat(outcome).isEqualTo(new LogoOutcome.Stored(POSTING_LOGO));
        }

        @Test
        void fromAgent_websiteNotAnAddress_isRefusedWithoutRequest() {
            Company company = company();

            LogoOutcome outcome = service.fromAgent(company.id(), new LogoHint(null, "http://"));

            assertThat(outcome).isEqualTo(new LogoOutcome.Refused("website 'http://' is not a web address"));
        }

        @Test
        void fromAgent_unknownCompany_throws() {
            assertThatThrownBy(() -> service.fromAgent("nope", new LogoHint(AGENT_LOGO, null)))
                    .isInstanceOf(UnknownCompanyException.class);
        }

        @Test
        void hint_withoutLinkAndWebsite_isRefused() {
            assertThatThrownBy(() -> new LogoHint(" ", null))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("logo needs a logoUrl, a website or both");
        }
    }

    @Nested
    class ReplacingAStoredLogo {

        private static final LogoPng OLD_PICTURE = new LogoPng(new byte[] {(byte) 0x89, 'P', 'N', 'G', 1});
        private static final LogoPng NEW_PICTURE = new LogoPng(new byte[] {(byte) 0x89, 'P', 'N', 'G', 2});

        private Company companyWithLogo() {
            Company company = company(CompanyFixture.create().withLogoStored(POSTING_LOGO, EARLIER));
            logos.save(company.id(), OLD_PICTURE);
            return company;
        }

        private byte[] pictureOf(Company company) {
            return logos.find(company.id()).orElseThrow().bytes();
        }

        @Test
        void fromAgent_newLogoUrl_replacesThePictureAndTheLink() {
            Company company = companyWithLogo();
            downloader.withPicture(AGENT_LOGO, NEW_PICTURE);

            LogoOutcome outcome = service.fromAgent(company.id(), new LogoHint(AGENT_LOGO, null));

            assertThat(outcome).isEqualTo(new LogoOutcome.Stored(AGENT_LOGO));
            assertThat(logoOf(company)).isEqualTo(new CompanyLogo.Stored(AGENT_LOGO, NOW));
            assertThat(pictureOf(company)).isEqualTo(NEW_PICTURE.bytes());
        }

        @Test
        void fromAgent_websiteOnly_replacesWithItsIcon() {
            Company company = companyWithLogo();
            downloader.withPicture(TOUCH_ICON, NEW_PICTURE);

            LogoOutcome outcome = service.fromAgent(company.id(), new LogoHint(null, WEBSITE));

            assertThat(outcome).isEqualTo(new LogoOutcome.Stored(TOUCH_ICON));
            assertThat(logoOf(company)).isEqualTo(new CompanyLogo.Stored(TOUCH_ICON, NOW));
        }

        @Test
        void fromAgent_noLinkGivesAPicture_keepsTheStoredLogoAndAnswersTheReasons() {
            Company company = companyWithLogo();
            downloader.withRefusal(AGENT_LOGO, "the file is an SVG");

            LogoOutcome outcome = service.fromAgent(company.id(), new LogoHint(AGENT_LOGO, "example.com"));

            String reasons = AGENT_LOGO + ": the file is an SVG; " + NO_ICON_DECLARED + "; " + TOUCH_ICON_MISSING + "; "
                    + FAVICON_MISSING;
            assertThat(outcome).isEqualTo(new LogoOutcome.NotReplaced(reasons));
            assertThat(logoOf(company)).isEqualTo(new CompanyLogo.Stored(POSTING_LOGO, EARLIER));
            assertThat(pictureOf(company)).isEqualTo(OLD_PICTURE.bytes());
            assertThat(downloader.asked()).containsExactly(AGENT_LOGO, TOUCH_ICON, FAVICON);
            assertThat(pages.asked()).containsExactly(WEBSITE);
        }

        @Test
        void fromAgent_theLinkOfTheStoredLogo_sendsNoRequest() {
            Company company = companyWithLogo();

            LogoOutcome outcome = service.fromAgent(company.id(), new LogoHint(POSTING_LOGO, "example.com"));

            assertThat(outcome).isEqualTo(new LogoOutcome.AlreadyFrom(POSTING_LOGO));
            assertThat(downloader.asked()).isEmpty();
            assertThat(pages.asked()).isEmpty();
            assertThat(logoOf(company)).isEqualTo(new CompanyLogo.Stored(POSTING_LOGO, EARLIER));
        }
    }

    @Nested
    class FromHomePage {

        @Test
        void fromAgent_pageDeclaresAnIcon_storesIt() {
            Company company = company();
            pages.withIcon(WEBSITE, PAGE_ICON);
            downloader.withPicture(PAGE_ICON);

            LogoOutcome outcome = service.fromAgent(company.id(), new LogoHint(null, WEBSITE));

            assertThat(outcome).isEqualTo(new LogoOutcome.Stored(PAGE_ICON));
            assertThat(logoOf(company)).isEqualTo(new CompanyLogo.Stored(PAGE_ICON, NOW));
        }

        @Test
        void fromAgent_websiteWithoutScheme_readsItOverHttps() {
            Company company = company();

            service.fromAgent(company.id(), new LogoHint(null, "example.com"));

            assertThat(pages.asked()).containsExactly(WEBSITE);
        }

        @Test
        void fromAgent_declaredIconRefused_triesTheTouchIconThenTheFaviconOfTheRoot() {
            Company company = company();
            pages.withIcon(WEBSITE, PAGE_ICON);

            service.fromAgent(company.id(), new LogoHint(null, WEBSITE));

            assertThat(downloader.asked()).containsExactly(PAGE_ICON, TOUCH_ICON, FAVICON);
        }

        @Test
        void fromAgent_declaredIconRefused_namesThePageInTheReason() {
            Company company = company();
            pages.withIcon(WEBSITE, PAGE_ICON);

            LogoOutcome outcome = service.fromAgent(company.id(), new LogoHint(null, WEBSITE));

            assertThat(outcome)
                    .isEqualTo(new LogoOutcome.Refused(PAGE_ICON + " (declared by " + WEBSITE + "): " + PAGE_ICON
                            + " answered HTTP 404; " + TOUCH_ICON_MISSING + "; " + FAVICON_MISSING));
        }

        @Test
        void fromAgent_declaredIconIsTheTouchIconOfTheRoot_isAskedOnce() {
            Company company = company();
            pages.withIcon(WEBSITE, TOUCH_ICON);

            service.fromAgent(company.id(), new LogoHint(null, WEBSITE));

            assertThat(downloader.asked()).containsExactly(TOUCH_ICON, FAVICON);
        }

        @Test
        void fromAgent_declaredIconIsTheFaviconOfTheRoot_isAskedOnce() {
            Company company = company();
            pages.withIcon(WEBSITE, FAVICON);

            service.fromAgent(company.id(), new LogoHint(null, WEBSITE));

            assertThat(downloader.asked()).containsExactly(FAVICON, TOUCH_ICON);
        }

        @Test
        void fromAgent_pageRedirected_triesTheIconsOfTheAnsweringSite() {
            Company company = company();
            pages.withRedirect(WEBSITE, "https://www.example.ch/de/home");

            service.fromAgent(company.id(), new LogoHint(null, WEBSITE));

            assertThat(downloader.asked())
                    .containsExactly(
                            "https://www.example.ch/apple-touch-icon.png", "https://www.example.ch/favicon.ico");
        }

        @Test
        void fromAgent_pageFailing_triesTheTouchIconOfTheWebsiteAndKeepsBothReasons() {
            Company company = company();
            pages.withTemporaryFailure(WEBSITE);

            LogoOutcome outcome = service.fromAgent(company.id(), new LogoHint(null, WEBSITE));

            String reasons =
                    WEBSITE + ": " + WEBSITE + " answered HTTP 503; " + TOUCH_ICON_MISSING + "; " + FAVICON_MISSING;
            assertThat(outcome).isEqualTo(new LogoOutcome.Refused(reasons));
            assertThat(logoOf(company)).isEqualTo(new CompanyLogo.Refused(WEBSITE, reasons, NOW));
        }

        @Test
        void fromAgent_logoUrlAndPageIconRefused_stopsAtFourRequests() {
            Company company = company();
            pages.withIcon(WEBSITE, PAGE_ICON);

            service.fromAgent(company.id(), new LogoHint(AGENT_LOGO, WEBSITE));

            assertThat(pages.asked()).containsExactly(WEBSITE);
            assertThat(downloader.asked()).containsExactly(AGENT_LOGO, PAGE_ICON, TOUCH_ICON);
        }

        @Test
        void fromAgent_logoUrlRefusedAndPageWithoutIcon_triesTheTouchIconAndTheFavicon() {
            Company company = company();

            service.fromAgent(company.id(), new LogoHint(AGENT_LOGO, WEBSITE));

            assertThat(downloader.asked()).containsExactly(AGENT_LOGO, TOUCH_ICON, FAVICON);
        }

        @Test
        void fromAgent_pageWithoutIconAndNoTouchIcon_storesTheFavicon() {
            Company company = company();
            downloader.withPicture(FAVICON);

            LogoOutcome outcome = service.fromAgent(company.id(), new LogoHint(null, WEBSITE));

            assertThat(outcome).isEqualTo(new LogoOutcome.Stored(FAVICON));
            assertThat(logoOf(company)).isEqualTo(new CompanyLogo.Stored(FAVICON, NOW));
        }
    }

    @Nested
    class RecheckSiteRefusals {

        private static final String ROOT_ONLY_REFUSAL = TOUCH_ICON + ": " + TOUCH_ICON + " answered HTTP 404";
        private static final String HOME_PAGE_FORBIDDEN = WEBSITE + ": " + WEBSITE + " answered HTTP 403; " + TOUCH_ICON
                + ": " + TOUCH_ICON + " answered HTTP 403";
        private static final String LOGO_SERVICE = "https://img.logoservice.example/example.com";
        private static final String LOGO_SERVICE_UNAUTHORIZED = LOGO_SERVICE + ": " + LOGO_SERVICE
                + " answered HTTP 401; " + NO_ICON_DECLARED + "; " + TOUCH_ICON_MISSING + "; " + FAVICON_MISSING;
        private static final String NO_ICON_BEFORE_THE_FAVICON = OLD_NO_ICON_DECLARED + "; " + TOUCH_ICON_MISSING;

        @Test
        void recheckSiteRefusals_homePageForbidden_listsTheCompanyAgain() {
            Company company = company(CompanyFixture.create()
                    .withName("Brienz Banking")
                    .withLogoRefused(WEBSITE, HOME_PAGE_FORBIDDEN, EARLIER));

            List<String> listed = service.recheckSiteRefusals();

            assertThat(listed).containsExactly("Brienz Banking");
            assertThat(service.logosToFind(20)).extracting(Company::id).containsExactly(company.id());
        }

        @Test
        void recheckSiteRefusals_homePageForbiddenSecondCall_listsNone() {
            company(CompanyFixture.create().withLogoRefused(WEBSITE, HOME_PAGE_FORBIDDEN, EARLIER));
            service.recheckSiteRefusals();

            assertThat(service.recheckSiteRefusals()).isEmpty();
        }

        @Test
        void recheckSiteRefusals_logoServiceUnauthorized_keepsTheRefusal() {
            Company company =
                    company(CompanyFixture.create().withLogoRefused(LOGO_SERVICE, LOGO_SERVICE_UNAUTHORIZED, EARLIER));

            service.recheckSiteRefusals();

            assertThat(logoOf(company))
                    .isEqualTo(new CompanyLogo.Refused(LOGO_SERVICE, LOGO_SERVICE_UNAUTHORIZED, EARLIER));
        }

        @Test
        void recheckSiteRefusals_siteRootRefusedBeforePagesWereRead_listsTheCompanyAgain() {
            Company company = company(CompanyFixture.create()
                    .withName("Brienz Banking")
                    .withLogoRefused(WEBSITE, ROOT_ONLY_REFUSAL, EARLIER));

            List<String> listed = service.recheckSiteRefusals();

            assertThat(listed).containsExactly("Brienz Banking");
            assertThat(service.logosToFind(20)).extracting(Company::id).containsExactly(company.id());
        }

        @Test
        void recheckSiteRefusals_secondCall_listsNone() {
            company(CompanyFixture.create().withLogoRefused(WEBSITE, ROOT_ONLY_REFUSAL, EARLIER));
            service.recheckSiteRefusals();

            assertThat(service.recheckSiteRefusals()).isEmpty();
        }

        @Test
        void recheckSiteRefusals_noIconDeclaredBeforeTheFavicon_listsTheCompanyAgain() {
            Company company = company(CompanyFixture.create()
                    .withName("Brienz Banking")
                    .withLogoRefused(WEBSITE, NO_ICON_BEFORE_THE_FAVICON, EARLIER));

            List<String> listed = service.recheckSiteRefusals();

            assertThat(listed).containsExactly("Brienz Banking");
            assertThat(service.logosToFind(20)).extracting(Company::id).containsExactly(company.id());
        }

        @Test
        void recheckSiteRefusals_noIconDeclaredBeforeTheFaviconSecondCall_listsNone() {
            company(CompanyFixture.create().withLogoRefused(WEBSITE, NO_ICON_BEFORE_THE_FAVICON, EARLIER));
            service.recheckSiteRefusals();

            assertThat(service.recheckSiteRefusals()).isEmpty();
        }

        @Test
        void recheckSiteRefusals_listedAgainAndRefusedOnceMore_listsNone() {
            Company company =
                    company(CompanyFixture.create().withLogoRefused(WEBSITE, NO_ICON_BEFORE_THE_FAVICON, EARLIER));
            service.recheckSiteRefusals();
            service.fromAgent(company.id(), new LogoHint(null, WEBSITE));

            assertThat(service.recheckSiteRefusals()).isEmpty();
        }

        @Test
        void recheckSiteRefusals_pictureRefused_keepsTheRefusal() {
            Company company =
                    company(CompanyFixture.create().withLogoRefused(AGENT_LOGO, "the file is an SVG", EARLIER));

            service.recheckSiteRefusals();

            assertThat(logoOf(company)).isEqualTo(new CompanyLogo.Refused(AGENT_LOGO, "the file is an SVG", EARLIER));
        }

        @Test
        void recheckSiteRefusals_touchIconDeclaredByThePageRefused_keepsTheRefusal() {
            Company company = company();
            pages.withIcon(WEBSITE, TOUCH_ICON);
            service.fromAgent(company.id(), new LogoHint(null, WEBSITE));

            assertThat(service.recheckSiteRefusals()).isEmpty();
        }

        @Test
        void recheckSiteRefusals_refusedAfterThePageWasRead_keepsTheRefusal() {
            Company company = company();
            service.fromAgent(company.id(), new LogoHint(null, WEBSITE));

            assertThat(service.recheckSiteRefusals()).isEmpty();
        }
    }

    @Nested
    class ToFind {

        @Test
        void logosToFind_noLogoAndNoPostingLink_isListed() {
            Company company = company();

            assertThat(service.logosToFind(20)).extracting(Company::id).containsExactly(company.id());
        }

        @Test
        void logosToFind_postingLinkWaiting_isLeftToTheServer() {
            Company company = company();
            postingOf(company, "a1", POSTING_LOGO);

            assertThat(service.logosToFind(20)).isEmpty();
        }

        @Test
        void logosToFind_companyWaitingForItsText_isLeftToTheServer() {
            store(vacancies, cardOf(company(), "a1").withLogoUrl(POSTING_LOGO).discovered());

            assertThat(service.logosToFind(20)).isEmpty();
        }

        @Test
        void logosToFind_linkRefusedForGood_isLeftOut() {
            company(CompanyFixture.create().withLogoRefused(AGENT_LOGO, "the file is an SVG", EARLIER));

            assertThat(service.logosToFind(20)).isEmpty();
        }

        @Test
        void logosToFind_linkFailingForAWhileWithAttemptsLeft_isListed() {
            Company company = company(CompanyFixture.create().withLogoFailing(AGENT_LOGO, 1, EARLIER));

            assertThat(service.logosToFind(20)).extracting(Company::id).containsExactly(company.id());
        }

        @Test
        void logosToFind_linkFailingForAWhileWithoutAttemptsLeft_isLeftOut() {
            company(CompanyFixture.create().withLogoFailing(AGENT_LOGO, 3, EARLIER));

            assertThat(service.logosToFind(20)).isEmpty();
        }

        @Test
        void logosToFind_logoStored_isLeftOut() {
            company(CompanyFixture.create().withLogoStored(POSTING_LOGO, EARLIER));

            assertThat(service.logosToFind(20)).isEmpty();
        }

        @Test
        void logosToFind_markedNotFound_isLeftOut() {
            Company company = company();
            service.notFound(company.id());

            assertThat(service.logosToFind(20)).isEmpty();
        }

        @Test
        void notFound_companyWithLogo_keepsIt() {
            Company company = company(CompanyFixture.create().withLogoStored(POSTING_LOGO, EARLIER));

            service.notFound(company.id());

            assertThat(logoOf(company)).isEqualTo(new CompanyLogo.Stored(POSTING_LOGO, EARLIER));
        }

        @Test
        void fetchFromPostings_markedNotFoundThenAPostingLogo_downloadsIt() throws InterruptedException {
            Company company = company(CompanyFixture.create().withLogoNotFound(EARLIER));
            postingOf(company, "a1", POSTING_LOGO);
            downloader.withPicture(POSTING_LOGO);

            service.fetchFromPostings();

            assertThat(logoOf(company)).isEqualTo(new CompanyLogo.Stored(POSTING_LOGO, NOW));
        }

        @Test
        void logosToFind_moreThanTheLimit_givesTheFirstByName() {
            company(CompanyFixture.create().withName("Beta AG"));
            company(CompanyFixture.create().withName("Alpha AG"));
            company(CompanyFixture.create().withName("Gamma AG"));

            assertThat(service.logosToFind(2)).extracting(Company::name).containsExactly("Alpha AG", "Beta AG");
        }
    }

    @Nested
    class Picture {

        @Test
        void logo_stored_givesThePicture() {
            Company company = company(CompanyFixture.create().withLogoStored(POSTING_LOGO, EARLIER));
            logos.save(company.id(), FakeLogoDownloader.PICTURE);

            assertThat(service.logo(company.id()))
                    .hasValueSatisfying(bytes -> assertThat(bytes).isEqualTo(FakeLogoDownloader.PICTURE.bytes()));
        }

        @Test
        void companiesWithLogo_storedAndNot_listsTheStoredOnly() {
            Company withLogo =
                    company(CompanyFixture.create().withName("Logo AG").withLogoStored(POSTING_LOGO, EARLIER));
            company(CompanyFixture.create().withName("Bare AG"));

            assertThat(service.companiesWithLogo()).containsExactly(withLogo.id());
        }

        @Test
        void logo_none_isEmpty() {
            Company company = company();

            assertThat(service.logo(company.id())).isEmpty();
        }

        @Test
        void logo_unknownCompany_throws() {
            assertThatThrownBy(() -> service.logo("nope")).isInstanceOf(UnknownCompanyException.class);
        }
    }
}
