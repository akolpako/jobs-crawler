package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.akolpako.jobscrawler.adapter.out.source.SentRequests;
import io.github.akolpako.jobscrawler.adapter.out.source.VacancySourceContract;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.out.collect.PostingText;
import io.github.akolpako.jobscrawler.application.port.out.collect.SearchPage;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceThrottledException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceUnavailableException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancyNotFoundException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.domain.config.SearchQuery;
import io.github.akolpako.jobscrawler.domain.config.SourceLimits;
import io.github.akolpako.jobscrawler.domain.fixture.SourceRequestFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.run.RequestEndpoint;
import io.github.akolpako.jobscrawler.domain.run.RequestOutcome;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.test.web.client.response.DefaultResponseCreator;
import org.springframework.web.client.RestClient;

class LinkedInSourceTest extends VacancySourceContract {

    private static final Duration DAY = Duration.ofDays(1);
    private static final SearchQuery JAVA_IN_SWITZERLAND = new SearchQuery("java", "Switzerland");
    private static final String SEARCH_URL = "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search"
            + "?keywords=java&location=Switzerland&f_TPR=r86400&f_JT=F&start=0";
    private static final String SECOND_PAGE_URL = SEARCH_URL.replace("start=0", "start=10");
    private static final String POSTING_URL = "https://www.linkedin.com/jobs-guest/jobs/api/jobPosting/";
    private static final String OPEN_ID = "4000000101";
    private static final String CLOSED_ID = "4000000102";
    private static final String UNKNOWN_ID = "4000000199";
    private static final String CLOSED_BANNER = "<figure class=\"closed-job closed-job__flavor topcard__flavor-row\">";
    private static final String FIRST_PARAGRAPH = "<p><strong>About Rheinbogen</strong></p>";

    private final SentRequests sent = new SentRequests();
    private final RestClient.Builder builder = RestClient.builder().requestInterceptor(sent);
    private final MockRestServiceServer server =
            MockRestServiceServer.bindTo(builder).build();
    private final LinkedInSource source = new LinkedInSource(builder, CLOCK);

    @Override
    protected VacancySource adapter() {
        return source;
    }

    @Override
    protected SentRequests sentRequests() {
        return sent;
    }

    @Override
    protected Map<String, String> expectedHeaders() {
        return Map.ofEntries(ChromeHeaders.ALWAYS.toArray(Map.Entry[]::new));
    }

    @Override
    protected Optional<URI> expectedTermsUrl() {
        return Optional.of(URI.create("https://www.linkedin.com/legal/user-agreement"));
    }

    @Override
    protected SearchQuery givenSearchWithCards() {
        givenSearchResponse(page("search-page.html"));
        return JAVA_IN_SWITZERLAND;
    }

    @Override
    protected String givenOpenVacancy() {
        givenPostingResponse(OPEN_ID, page("job-posting-open.html"));
        return OPEN_ID;
    }

    @Override
    protected String givenTakenDownVacancy() {
        givenPostingResponse(CLOSED_ID, page("job-posting-closed.html"));
        return CLOSED_ID;
    }

    @Override
    protected String townOfTheSite() {
        return "Zürich";
    }

    @Override
    protected URI givenSearchOfJavaInTownOfTheSite() {
        String address = "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search"
                + "?keywords=java&location=Z%C3%BCrich&f_TPR=r86400&f_JT=F&start=0";
        server.expect(requestTo(address)).andRespond(page("search-page.html"));
        return URI.create(address);
    }

    @Override
    protected SearchQuery givenSearchBlocked() {
        givenSearchResponse(tooManyRequests());
        return JAVA_IN_SWITZERLAND;
    }

    @Override
    protected SearchQuery givenSearchBlockedWithRetryAfter(String retryAfter) {
        givenSearchResponse(tooManyRequests().header(HttpHeaders.RETRY_AFTER, retryAfter));
        return JAVA_IN_SWITZERLAND;
    }

    @Override
    protected String givenVacancyBlocked() {
        givenPostingResponse(OPEN_ID, tooManyRequests());
        return OPEN_ID;
    }

    @Override
    protected SearchQuery givenSearchOfUnknownShape() {
        givenSearchResponse(withSuccess("<html><body><h1>Find your next job</h1></body></html>", MediaType.TEXT_HTML));
        return JAVA_IN_SWITZERLAND;
    }

    @Test
    void defaultConfig_hasNoKeywordsAndTheLimitsOfTheGuestSearch() {
        assertThat(source.defaultConfig()).satisfies(config -> {
            assertThat(config.keywords()).isEmpty();
            assertThat(config.limits()).isEqualTo(new SourceLimits(10, 50, 8000, 360, 150));
        });
    }

    @Test
    void session_secondRequest_sendsTheHeadersInTheOrderOfChrome() {
        givenSearchResponse(withSuccess(html("search-page.html"), MediaType.TEXT_HTML)
                .header(HttpHeaders.SET_COOKIE, "lidc=\"b=VGST07\"; Path=/"));
        givenSearchResponse(page("search-page.html"));
        VacancySource run = source.session();
        run.search(JAVA_IN_SWITZERLAND, Duration.ofDays(1), 0);

        run.search(JAVA_IN_SWITZERLAND, Duration.ofDays(1), 0);

        assertThat(sent.headers())
                .last()
                .extracting(headers -> List.copyOf(headers.headerNames()), InstanceOfAssertFactories.list(String.class))
                .filteredOn(name -> !HttpHeaders.CONTENT_LENGTH.equals(name))
                .containsExactly(
                        "sec-ch-ua",
                        "sec-ch-ua-mobile",
                        "sec-ch-ua-platform",
                        "User-Agent",
                        "Accept",
                        "Sec-Fetch-Site",
                        "Sec-Fetch-Mode",
                        "Sec-Fetch-Dest",
                        "Referer",
                        "Accept-Encoding",
                        "Accept-Language",
                        "Cookie");
    }

    @Test
    void secChUa_chrome158_namesItsGreaseBrandSecondOfThree() {
        assertThat(ChromeHeaders.SEC_CH_UA)
                .isEqualTo("\"Chromium\";v=\"158\", \"Not.A/Brand\";v=\"24\", \"Google Chrome\";v=\"158\"");
    }

    @Nested
    class Search {

        @ParameterizedTest
        @CsvSource(
                nullValues = "null",
                value = {
                    "java, Switzerland, P1D, 0, keywords=java&location=Switzerland&f_TPR=r86400&f_JT=F&start=0",
                    "tech lead, Zurich, PT36H, 2, keywords=tech%20lead&location=Zurich&f_TPR=r129600&f_JT=F&start=20",
                    "c++, null, P7D, 1, keywords=c%2B%2B&f_TPR=r604800&f_JT=F&start=10"
                })
        void search_query_asksFullTimePostingsOfThePeriodTenAPage(
                String keywords, String location, Duration period, int page, String parameters) {
            server.expect(requestTo(
                            "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?" + parameters))
                    .andExpect(method(HttpMethod.GET))
                    .andRespond(page("search-page.html"));

            source.search(new SearchQuery(keywords, location), period, page);

            server.verify();
        }

        @Test
        void search_query_comesFromItsSearchPage() {
            givenSearchOfJavaInTownOfTheSite();

            source.search(new SearchQuery("java", "Zürich"), DAY, 0);

            assertThat(sent.headers())
                    .singleElement()
                    .satisfies(headers -> assertThat(headers.toSingleValueMap())
                            .containsEntry(
                                    HttpHeaders.REFERER,
                                    "https://www.linkedin.com/jobs/search/?keywords=java&location=Z%C3%BCrich")
                            .containsEntry("Sec-Fetch-Site", "same-origin")
                            .doesNotContainKey("Sec-Fetch-User"));
        }

        @Test
        void search_savedPage_readsAllTenCards() {
            givenSearchResponse(page("search-page.html"));

            SearchPage page = source.search(JAVA_IN_SWITZERLAND, DAY, 0);

            assertThat(page.cards()).hasSize(10).allSatisfy(card -> {
                assertThat(card.company()).isNotBlank();
                assertThat(card.city()).isNotBlank();
                assertThat(card.postedAt()).isNotNull();
                assertThat(card.url()).doesNotContain("?").endsWith(card.externalId());
            });
        }

        @Test
        void search_savedPage_mapsFirstCard() {
            givenSearchResponse(page("search-page.html"));

            SearchPage page = source.search(JAVA_IN_SWITZERLAND, DAY, 0);

            assertThat(page.cards())
                    .first()
                    .isEqualTo(VacancyCardFixture.create()
                            .withSource("linkedin")
                            .withExternalId("4000000201")
                            .withUrl("https://ch.linkedin.com/jobs/view/"
                                    + "software-engineer-payments-java-spring-boot-at-rheinbogen-payments-4000000201")
                            .withRole("Software Engineer - Payments (Java / Spring Boot)")
                            .withCompany("Rheinbogen Payments")
                            .withCity("Zurich, Switzerland")
                            .withPostedAt(LocalDate.of(2026, 10, 18))
                            .withLogoUrl("https://media.licdn.com/dms/image/v2/E0EXAMPLE01/company-logo_100_100/"
                                    + "company-logo_100_100/0/1700000000001/rheinbogen_logo?e=2147483647&v=beta"
                                    + "&t=rheinbogenExample0Token000000000")
                            .build());
        }

        @Test
        void search_savedPage_takesLogosOfTheCdnOnly() {
            givenSearchResponse(page("search-page.html"));

            SearchPage page = source.search(JAVA_IN_SWITZERLAND, DAY, 0);

            assertThat(page.cards())
                    .extracting(VacancyCard::logoUrl)
                    .filteredOn(Objects::nonNull)
                    .isNotEmpty()
                    .allSatisfy(logo -> assertThat(logo)
                            .startsWith("https://media.licdn.com/")
                            .contains("/company-logo_"));
        }

        @Test
        void search_card_mapsItWithItsLinkWithoutTracking() {
            givenSearchResponse(page("search-made-up.html"));

            SearchPage page = source.search(JAVA_IN_SWITZERLAND, DAY, 0);

            assertThat(page.cards())
                    .first()
                    .isEqualTo(VacancyCardFixture.create()
                            .withSource("linkedin")
                            .withExternalId(OPEN_ID)
                            .withUrl(
                                    "https://ch.linkedin.com/jobs/view/tech-lead-settlement-payouts-at-rheinbogen-payments-4000000101")
                            .withRole("Tech Lead – Settlement & Payouts (80-100%)")
                            .withCompany("Rheinbogen Payments")
                            .withCity("Zurich, Zurich, Switzerland")
                            .withPostedAt(LocalDate.of(2026, 10, 19))
                            .build());
        }

        @Test
        void search_cardWithoutCompanyOrPostingLink_hasNoCompanyAndTheCanonicalAddress() {
            givenSearchResponse(page("search-made-up.html"));

            SearchPage page = source.search(JAVA_IN_SWITZERLAND, DAY, 0);

            assertThat(page.cards())
                    .filteredOn(card -> card.externalId().equals("4000000111"))
                    .singleElement()
                    .extracting(VacancyCard::company, VacancyCard::url)
                    .containsExactly(null, "https://www.linkedin.com/jobs/view/4000000111/");
        }

        @Test
        void search_brokenAndRepeatedCards_keepsTheOthers() {
            givenSearchResponse(page("search-made-up.html"));

            SearchPage page = source.search(JAVA_IN_SWITZERLAND, DAY, 0);

            assertThat(page.cards()).extracting(VacancyCard::externalId).containsExactly(OPEN_ID, "4000000111");
        }

        @Test
        void search_pageWithCards_isNotLast() {
            givenSearchResponse(page("search-made-up.html"));

            SearchPage page = source.search(JAVA_IN_SWITZERLAND, DAY, 0);

            assertThat(page.last()).isFalse();
        }

        @Test
        void search_laterEmptyPage_isLast() {
            server.expect(requestTo(SECOND_PAGE_URL)).andRespond(withSuccess("", MediaType.TEXT_HTML));

            SearchPage page = source.search(JAVA_IN_SWITZERLAND, DAY, 1);

            assertThat(page).extracting(SearchPage::cards, SearchPage::last).containsExactly(List.of(), true);
        }

        @Test
        void search_wordThatMatchesNothing_readsTheUnrelatedPostingsTheSiteGives() {
            givenSearchResponse(page("search-no-match.html"));

            SearchPage page = source.search(JAVA_IN_SWITZERLAND, DAY, 0);

            assertThat(page.cards()).hasSize(10);
        }

        @Test
        void search_firstPageEmpty_throwsSourceException() {
            givenSearchResponse(withSuccess("", MediaType.TEXT_HTML));

            assertThatThrownBy(() -> source.search(JAVA_IN_SWITZERLAND, DAY, 0))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("no card on the first page (0 list items)");
        }

        @Test
        void search_firstPageOfAnotherLayout_throwsSourceException() {
            givenSearchResponse(withSuccess(
                    html("search-page.html").replace("base-search-card__title", "job-title"), MediaType.TEXT_HTML));

            assertThatThrownBy(() -> source.search(JAVA_IN_SWITZERLAND, DAY, 0))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("no card on the first page (10 list items)");
        }

        @Test
        void search_laterPageRefused_isLast() {
            server.expect(requestTo(SECOND_PAGE_URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST));

            SearchPage page = source.search(JAVA_IN_SWITZERLAND, DAY, 1);

            assertThat(page.last()).isTrue();
        }

        @Test
        void search_firstPageRefused_throwsSourceException() {
            givenSearchResponse(withStatus(HttpStatus.BAD_REQUEST));

            assertThatThrownBy(() -> source.search(JAVA_IN_SWITZERLAND, DAY, 0))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("HTTP 400");
        }

        @Test
        void search_laterPageCheck_throwsThrottled() {
            server.expect(requestTo(SECOND_PAGE_URL)).andRespond(checkPage());

            assertThatThrownBy(() -> source.search(JAVA_IN_SWITZERLAND, DAY, 1))
                    .isExactlyInstanceOf(SourceThrottledException.class);
        }

        @Test
        void search_check_namesTheHeadersOfTheAnswer() {
            givenSearchResponse(checkPage().header("X-Li-Fabric", "prod-lor1"));

            assertThatThrownBy(() -> source.search(JAVA_IN_SWITZERLAND, DAY, 0))
                    .asInstanceOf(InstanceOfAssertFactories.type(SourceThrottledException.class))
                    .extracting(SourceThrottledException::headers)
                    .asInstanceOf(InstanceOfAssertFactories.list(String.class))
                    .contains("X-Li-Fabric", "Set-Cookie")
                    .doesNotContain("prod-lor1");
        }

        @Test
        void session_afterCheck_sendsNoCookieOfTheCheck() {
            givenSearchResponse(checkPage());
            givenSearchResponse(page("search-page.html"));
            VacancySource run = source.session();
            assertThatThrownBy(() -> run.search(JAVA_IN_SWITZERLAND, DAY, 0))
                    .isExactlyInstanceOf(SourceThrottledException.class);

            run.search(JAVA_IN_SWITZERLAND, DAY, 0);

            assertThat(sent.headers())
                    .last()
                    .satisfies(headers ->
                            assertThat(headers.get(HttpHeaders.COOKIE)).isNull());
        }

        @Test
        void search_laterPageTooManyRequests_throwsBlocked() {
            server.expect(requestTo(SECOND_PAGE_URL)).andRespond(tooManyRequests());

            assertThatThrownBy(() -> source.search(JAVA_IN_SWITZERLAND, DAY, 1))
                    .isInstanceOf(SourceBlockedException.class);
        }

        @Test
        void search_captchaPage_throwsBlocked() {
            givenSearchResponse(
                    withSuccess("<html><body>Please complete the CAPTCHA</body></html>", MediaType.TEXT_HTML));

            assertThatThrownBy(() -> source.search(JAVA_IN_SWITZERLAND, DAY, 0))
                    .isInstanceOf(SourceBlockedException.class);
        }

        @Test
        void search_negativePage_isRejected() {
            assertThatThrownBy(() -> source.search(JAVA_IN_SWITZERLAND, DAY, -1))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("page must not be negative");
        }
    }

    @Nested
    class Failures {

        static Stream<Arguments> answers() {
            return Stream.of(
                    Arguments.of(withStatus(HttpStatus.FORBIDDEN), SourceBlockedException.class),
                    Arguments.of(withStatus(HttpStatusCode.valueOf(999)), SourceBlockedException.class),
                    Arguments.of(redirectTo("https://www.linkedin.com/authwall?trk=x"), SourceBlockedException.class),
                    Arguments.of(redirectTo("https://www.linkedin.com/jobs/view/4000000101"), SourceException.class),
                    Arguments.of(withStatus(HttpStatus.SERVICE_UNAVAILABLE), SourceUnavailableException.class),
                    Arguments.of(notFoundWithPage(), SourceException.class),
                    Arguments.of(
                            withStatus(HttpStatus.TOO_MANY_REQUESTS)
                                    .contentType(MediaType.TEXT_HTML)
                                    .body(new ClassPathResource("linkedin/throttled-429.html")),
                            SourceThrottledException.class),
                    Arguments.of(checkPage().header(HttpHeaders.RETRY_AFTER, "60"), SourceBlockedException.class),
                    Arguments.of(tooManyRequests(), SourceBlockedException.class),
                    Arguments.of(
                            withException(new SocketTimeoutException("Read timed out")),
                            SourceUnavailableException.class));
        }

        @ParameterizedTest
        @MethodSource("answers")
        void search_answer_throwsMatchingException(ResponseCreator answer, Class<? extends SourceException> expected) {
            givenSearchResponse(answer);

            assertThatThrownBy(() -> source.search(JAVA_IN_SWITZERLAND, DAY, 0)).isExactlyInstanceOf(expected);
        }

        @ParameterizedTest
        @MethodSource("answers")
        void fetchText_answer_throwsMatchingException(
                ResponseCreator answer, Class<? extends SourceException> expected) {
            givenPostingResponse(OPEN_ID, answer);

            assertThatThrownBy(() -> source.fetchText(OPEN_ID)).isExactlyInstanceOf(expected);
        }

        @Test
        void search_blocked_namesTheHeadersOfTheAnswer() {
            givenSearchResponse(
                    tooManyRequests().header("X-Li-Fabric", "prod-lor1").header("Set-Cookie", "lidc=x"));

            assertThatThrownBy(() -> source.search(JAVA_IN_SWITZERLAND, DAY, 0))
                    .asInstanceOf(InstanceOfAssertFactories.type(SourceBlockedException.class))
                    .extracting(SourceBlockedException::headers)
                    .asInstanceOf(InstanceOfAssertFactories.list(String.class))
                    .contains("X-Li-Fabric", "Set-Cookie", "Content-Type")
                    .doesNotContain("prod-lor1", "lidc=x");
        }

        @Test
        void fetchText_ordinaryRedirect_namesItsTarget() {
            givenPostingResponse(OPEN_ID, redirectTo("https://www.linkedin.com/jobs/view/4000000101"));

            assertThatThrownBy(() -> source.fetchText(OPEN_ID))
                    .hasMessageContaining("HTTP 302, redirect to https://www.linkedin.com/jobs/view/4000000101");
        }
    }

    @Nested
    class FetchText {

        @Test
        void fetchText_posting_isFetchedByTheSearchPage() {
            givenPostingResponse(OPEN_ID, page("job-posting-open.html"));

            source.fetchText(OPEN_ID);

            assertThat(sent.headers())
                    .singleElement()
                    .satisfies(headers -> assertThat(headers.toSingleValueMap())
                            .containsEntry("Sec-Fetch-Site", "same-origin")
                            .containsEntry(HttpHeaders.REFERER, "https://www.linkedin.com/jobs/search/")
                            .doesNotContainKey("Sec-Fetch-User"));
        }

        @Test
        void fetchText_openPosting_returnsDescriptionThenCriteria() {
            givenPostingResponse(OPEN_ID, page("job-posting-open.html"));

            String text = source.fetchText(OPEN_ID).text();

            assertThat(text).startsWith("""
                    About Rheinbogen
                    Rheinbogen is a made-up payments company""").endsWith("""
                            please send us your CV today!
                            Seniority level: Mid-Senior level
                            Employment type: Full-time
                            Industries: Banking and Financial Services""");
        }

        @Test
        void fetchText_openPosting_givesEmploymentTypeOfCriteria() {
            givenPostingResponse(OPEN_ID, page("job-posting-open.html"));

            PostingText posting = source.fetchText(OPEN_ID);

            assertThat(posting.attrs()).isEqualTo(new Attrs(null, null, null, null, null, "Full-time"));
        }

        @Test
        void fetchText_openPosting_givesLogoOfTopCard() {
            givenPostingResponse(OPEN_ID, page("job-posting-open.html"));

            PostingText posting = source.fetchText(OPEN_ID);

            assertThat(posting.logoUrl())
                    .isEqualTo("https://media.licdn.com/dms/image/v2/E0EXAMPLE01/"
                            + "company-logo_100_100/company-logo_100_100/0/1700000000001/rheinbogen_logo?e=2147483647"
                            + "&v=beta&t=rheinbogenExample0Token000000000");
        }

        @Test
        void fetchText_noEmploymentTypeInCriteria_givesNoFacts() {
            givenPostingResponse(
                    OPEN_ID,
                    withSuccess(
                            html("job-posting-open.html").replace("Employment type", "Job function"),
                            MediaType.TEXT_HTML));

            PostingText posting = source.fetchText(OPEN_ID);

            assertThat(posting.attrs()).isEqualTo(Attrs.NONE);
        }

        @Test
        void fetchText_closedPhraseQuotedInDescription_returnsText() {
            givenPostingResponse(
                    OPEN_ID,
                    withSuccess(
                            html("job-posting-open.html")
                                    .replace(
                                            FIRST_PARAGRAPH,
                                            "<p class=\"closed-job__flavor\">No longer accepting applications</p>"
                                                    + FIRST_PARAGRAPH),
                            MediaType.TEXT_HTML));

            String text = source.fetchText(OPEN_ID).text();

            assertThat(text).startsWith("No longer accepting applications\nAbout Rheinbogen");
        }

        @Test
        void fetchText_noDescription_throwsTextNotReceived() {
            givenPostingResponse(
                    OPEN_ID,
                    withSuccess(
                            html("job-posting-open.html")
                                    .replace("show-more-less-html__markup", "show-more-less-html__skeleton"),
                            MediaType.TEXT_HTML));

            assertThatThrownBy(() -> source.fetchText(OPEN_ID))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("no description");
        }

        @Test
        void fetchText_fragmentOfAnotherPosting_throwsTextNotReceived() {
            givenPostingResponse(UNKNOWN_ID, page("job-posting-open.html"));

            assertThatThrownBy(() -> source.fetchText(UNKNOWN_ID))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("not of this posting [4000000101]");
        }

        @Test
        void fetchText_notFoundWithoutBody_throwsNotFound() {
            givenPostingResponse(OPEN_ID, withStatus(HttpStatus.NOT_FOUND));

            assertThatThrownBy(() -> source.fetchText(OPEN_ID))
                    .asInstanceOf(InstanceOfAssertFactories.type(VacancyNotFoundException.class))
                    .extracting(VacancyNotFoundException::bare)
                    .isEqualTo(true);
        }

        @Test
        void fetchText_loginWall_throwsTextNotReceived() {
            givenPostingResponse(
                    OPEN_ID,
                    withSuccess("<html><body><h1>Sign in to see the job</h1></body></html>", MediaType.TEXT_HTML));

            assertThatThrownBy(() -> source.fetchText(OPEN_ID)).isExactlyInstanceOf(SourceException.class);
        }
    }

    @Nested
    class IsOpen {

        @Test
        void isOpen_closedBannerQuotedInDescription_returnsTrue() {
            givenPostingResponse(
                    OPEN_ID,
                    withSuccess(
                            html("job-posting-open.html")
                                    .replace(
                                            FIRST_PARAGRAPH,
                                            CLOSED_BANNER + "No longer accepting applications</figure>"
                                                    + FIRST_PARAGRAPH),
                            MediaType.TEXT_HTML));

            assertThat(source.isOpen(OPEN_ID)).isTrue();
        }

        @Test
        void isOpen_neitherBannerNorApplyButton_throwsUnknown() {
            givenPostingResponse(
                    CLOSED_ID,
                    withSuccess(
                            html("job-posting-closed.html")
                                    .replace(CLOSED_BANNER, "<figure class=\"topcard__flavor-row\">"),
                            MediaType.TEXT_HTML));

            assertThatThrownBy(() -> source.isOpen(CLOSED_ID))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("cannot tell whether it is open");
        }

        @Test
        void isOpen_fragmentOfAnotherPosting_throwsUnknown() {
            givenPostingResponse(UNKNOWN_ID, page("job-posting-closed.html"));

            assertThatThrownBy(() -> source.isOpen(UNKNOWN_ID)).isExactlyInstanceOf(SourceException.class);
        }

        @Test
        void isOpen_notFoundWithPage_throwsUnknown() {
            givenPostingResponse(CLOSED_ID, notFoundWithPage());

            assertThatThrownBy(() -> source.isOpen(CLOSED_ID)).isExactlyInstanceOf(SourceException.class);
        }

        @Test
        void isOpen_notFoundWithoutBody_returnsFalse() {
            givenPostingResponse(CLOSED_ID, withStatus(HttpStatus.NOT_FOUND));

            assertThat(source.isOpen(CLOSED_ID)).isFalse();
        }
    }

    @Nested
    class Journal {

        private static final Instant SENT_AT = Instant.parse("2026-11-21T21:10:00Z");
        private static final String CHECK_COOKIE_VALUE = "example-check";
        private static final String GUEST_COOKIE_VALUE = "\"v=2&example-guest-value\"";

        private final MutableClock clock = new MutableClock(SENT_AT);
        private final VacancySource run = new LinkedInSource(builder, clock).session();

        @Test
        void journal_checkThenPassedRepeatThenPostingGone_recordsEveryAttempt() {
            givenCheckThenPassedRepeatThenPostingGone();

            searchTwiceAndFetchText();

            assertThat(run.journal())
                    .containsExactly(
                            SourceRequestFixture.create().sentAt(SENT_AT, 900).build(),
                            SourceRequestFixture.create()
                                    .withN(2)
                                    .withAttempt(2)
                                    .sentAt(SENT_AT.plusMillis(900), 400)
                                    .answered(200, RequestOutcome.OK)
                                    .withHeaders("prod-lva1", null, null)
                                    .withSetCookieNames("bcookie", "lidc")
                                    .build(),
                            SourceRequestFixture.create()
                                    .withN(3)
                                    .ofPosting(OPEN_ID)
                                    .sentAt(SENT_AT.plusMillis(1300), 300)
                                    .answered(404, RequestOutcome.GONE)
                                    .withHeaders(null, null, null)
                                    .withSetCookieNames()
                                    .build());
        }

        @Test
        void journal_answersSettingCookies_holdsNoCookieValue() {
            givenCheckThenPassedRepeatThenPostingGone();

            searchTwiceAndFetchText();

            assertThat(run.journal().toString())
                    .doesNotContain(CHECK_COOKIE_VALUE, "example-guest-value", "example-lidc-value");
        }

        @Test
        void journal_blockWithRetryAfterAndTimeout_recordsThemWithoutAnswerForTheTimeout() {
            givenSearchResponse(tooManyRequests().header(HttpHeaders.RETRY_AFTER, "3600"));
            givenPostingResponse(OPEN_ID, withException(new SocketTimeoutException("read timed out")));

            searchThenFetchTextBothFailing();

            assertThat(run.journal())
                    .extracting(
                            SourceRequest::endpoint,
                            SourceRequest::status,
                            SourceRequest::outcome,
                            SourceRequest::retryAfter)
                    .containsExactly(
                            tuple(RequestEndpoint.SEARCH, 429, RequestOutcome.BLOCKED, "3600"),
                            tuple(RequestEndpoint.POSTING, null, RequestOutcome.UNAVAILABLE, null));
        }

        @Test
        void journal_captchaPagesAnsweredOk_recordsThemBlocked() {
            givenSearchResponse(page("captcha-200.html"));
            givenPostingResponse(OPEN_ID, page("captcha-200.html"));

            searchThenFetchTextBlocked();

            assertThat(run.journal())
                    .extracting(SourceRequest::endpoint, SourceRequest::status, SourceRequest::outcome)
                    .containsExactly(
                            tuple(RequestEndpoint.SEARCH, 200, RequestOutcome.BLOCKED),
                            tuple(RequestEndpoint.POSTING, 200, RequestOutcome.BLOCKED));
        }

        @Test
        void journal_unreadablePagesAnsweredOk_recordsThemAsErrors() {
            givenSearchResponse(page("job-posting-open.html"));
            givenPostingResponse(CLOSED_ID, page("job-posting-open.html"));

            searchThenFetchTextUnreadable();

            assertThat(run.journal())
                    .extracting(SourceRequest::endpoint, SourceRequest::status, SourceRequest::outcome)
                    .containsExactly(
                            tuple(RequestEndpoint.SEARCH, 200, RequestOutcome.ERROR),
                            tuple(RequestEndpoint.POSTING, 200, RequestOutcome.ERROR));
        }

        @Test
        void journal_postingWithoutDescription_recordsItAsError() {
            givenPostingResponse(
                    OPEN_ID,
                    withSuccess(
                            html("job-posting-open.html")
                                    .replace("show-more-less-html__markup", "show-more-less-html__skeleton"),
                            MediaType.TEXT_HTML));

            assertThatThrownBy(() -> run.fetchText(OPEN_ID)).isExactlyInstanceOf(SourceException.class);

            assertThat(run.journal())
                    .extracting(SourceRequest::endpoint, SourceRequest::status, SourceRequest::outcome)
                    .containsExactly(tuple(RequestEndpoint.POSTING, 200, RequestOutcome.ERROR));
        }

        @Test
        void journal_openCheckWithoutBannerOrApplyButton_recordsItAsError() {
            givenPostingResponse(
                    CLOSED_ID,
                    withSuccess(
                            html("job-posting-closed.html")
                                    .replace(CLOSED_BANNER, "<figure class=\"topcard__flavor-row\">"),
                            MediaType.TEXT_HTML));

            assertThatThrownBy(() -> run.isOpen(CLOSED_ID)).isExactlyInstanceOf(SourceException.class);

            assertThat(run.journal())
                    .extracting(SourceRequest::endpoint, SourceRequest::status, SourceRequest::outcome)
                    .containsExactly(tuple(RequestEndpoint.POSTING, 200, RequestOutcome.ERROR));
        }

        @Test
        void journal_sourceOutsideARun_isEmpty() {
            givenSearchResponse(page("search-page.html"));
            source.search(JAVA_IN_SWITZERLAND, DAY, 0);

            List<SourceRequest> journal = source.journal();

            assertThat(journal).isEmpty();
        }

        private void givenCheckThenPassedRepeatThenPostingGone() {
            givenSearchResponse(after(
                    Duration.ofMillis(900),
                    checkPage().header("x-li-fabric", "prod-lor1").header("x-li-pop", "pop-ezh1")));
            givenSearchResponse(after(
                    Duration.ofMillis(400),
                    withSuccess(new ClassPathResource("linkedin/search-page.html"), MediaType.TEXT_HTML)
                            .header(HttpHeaders.SET_COOKIE, "bcookie=" + GUEST_COOKIE_VALUE + "; Path=/")
                            .header(HttpHeaders.SET_COOKIE, "lidc=example-lidc-value; Path=/")
                            .header("x-li-fabric", "prod-lva1")));
            givenPostingResponse(OPEN_ID, after(Duration.ofMillis(300), withStatus(HttpStatus.NOT_FOUND)));
        }

        private ResponseCreator after(Duration took, ResponseCreator response) {
            return request -> {
                clock.advance(took);
                return response.createResponse(request);
            };
        }

        private void searchTwiceAndFetchText() {
            try {
                run.search(JAVA_IN_SWITZERLAND, DAY, 0);
            } catch (SourceThrottledException e) {
                run.search(JAVA_IN_SWITZERLAND, DAY, 0);
            }
            try {
                run.fetchText(OPEN_ID);
            } catch (VacancyNotFoundException e) {
                return;
            }
            throw new AssertionError("the posting should be gone");
        }

        private void searchThenFetchTextBlocked() {
            assertThatThrownBy(() -> run.search(JAVA_IN_SWITZERLAND, DAY, 0))
                    .isExactlyInstanceOf(SourceBlockedException.class);
            assertThatThrownBy(() -> run.fetchText(OPEN_ID)).isExactlyInstanceOf(SourceBlockedException.class);
        }

        private void searchThenFetchTextUnreadable() {
            assertThatThrownBy(() -> run.search(JAVA_IN_SWITZERLAND, DAY, 0))
                    .isExactlyInstanceOf(SourceException.class);
            assertThatThrownBy(() -> run.fetchText(CLOSED_ID)).isExactlyInstanceOf(SourceException.class);
        }

        private void searchThenFetchTextBothFailing() {
            assertThatThrownBy(() -> run.search(JAVA_IN_SWITZERLAND, DAY, 0))
                    .isExactlyInstanceOf(SourceBlockedException.class);
            assertThatThrownBy(() -> run.fetchText(OPEN_ID)).isExactlyInstanceOf(SourceUnavailableException.class);
        }
    }

    private void givenSearchResponse(ResponseCreator response) {
        server.expect(requestTo(SEARCH_URL)).andRespond(response);
    }

    private void givenPostingResponse(String id, ResponseCreator response) {
        server.expect(requestTo(POSTING_URL + id)).andRespond(response);
    }

    private static DefaultResponseCreator tooManyRequests() {
        return withStatus(HttpStatus.TOO_MANY_REQUESTS)
                .contentType(MediaType.TEXT_HTML)
                .body(new ClassPathResource("linkedin/blocked-429.html"));
    }

    private static DefaultResponseCreator checkPage() {
        return withStatus(HttpStatus.TOO_MANY_REQUESTS)
                .contentType(MediaType.TEXT_HTML)
                .header(HttpHeaders.SET_COOKIE, "ccookie=example-check; Path=/")
                .body(new ClassPathResource("linkedin/throttled-429.html"));
    }

    private static ResponseCreator notFoundWithPage() {
        return withStatus(HttpStatus.NOT_FOUND)
                .contentType(MediaType.TEXT_HTML)
                .body("<html><body>Not here</body></html>");
    }

    private static ResponseCreator redirectTo(String location) {
        HttpHeaders headers = new HttpHeaders();
        headers.setLocation(URI.create(location));
        return withStatus(HttpStatus.FOUND).headers(headers);
    }

    private static ResponseCreator page(String fixture) {
        return withSuccess(new ClassPathResource("linkedin/" + fixture), MediaType.TEXT_HTML);
    }

    private static String html(String fixture) {
        try {
            return new ClassPathResource("linkedin/" + fixture).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
