package io.github.akolpako.jobscrawler.adapter.out.source.swissdevjobs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.never;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.akolpako.jobscrawler.adapter.out.source.EmployerPage;
import io.github.akolpako.jobscrawler.adapter.out.source.SentRequests;
import io.github.akolpako.jobscrawler.adapter.out.source.VacancySourceContract;
import io.github.akolpako.jobscrawler.application.port.out.collect.SearchPage;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceUnavailableException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancyNotFoundException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.domain.config.SearchQuery;
import io.github.akolpako.jobscrawler.domain.config.SourceLimits;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

class SwissDevJobsSourceTest extends VacancySourceContract {

    private static final Duration DAY = Duration.ofDays(1);
    private static final SearchQuery JAVA = new SearchQuery("java", null);
    private static final String LIST_URL = "https://swissdevjobs.ch/api/jobsLight";
    private static final String JOB_URL = "https://swissdevjobs.ch/api/jobWithUrl/";
    private static final String ALPWERK = "Alpwerk-Software-AG-Cloud-Engineer-Kubernetes-mwd";
    private static final String AAREHOF = "Aarehof-Consulting-Senior-Java-Entwickler-mwd";
    private static final String LIMMAT = "Limmat-Talent-AG-Java-Fullstack-Developer";
    private static final String GLATTAL = "Glattal-Cloud-AG-DevOps-Engineer";
    private static final String KORNHAUS = "Kornhaus-Engineering-AG-Senior-Java-Entwicklerin-80-100-";
    private static final String EMPLOYER_URL = "https://jobs.example.com/apply/42";

    private final SentRequests sent = new SentRequests();
    private final RestClient.Builder builder = RestClient.builder().requestInterceptor(sent);
    private final MockRestServiceServer server =
            MockRestServiceServer.bindTo(builder).build();
    private final SwissDevJobsSource source = new SwissDevJobsSource(builder, new EmployerPage(builder), CLOCK);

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
        return Map.of("Accept", "application/json", "User-Agent", "jobs-crawler");
    }

    @Override
    protected Optional<URI> expectedTermsUrl() {
        return Optional.of(
                URI.create("https://static.swissdevjobs.ch/documents/Terms-And-Conditions-2026-current.pdf"));
    }

    @Override
    protected SearchQuery givenSearchWithCards() {
        givenListResponse(json("jobs-light.json"));
        return JAVA;
    }

    @Override
    protected String givenOpenVacancy() {
        givenJobResponse(ALPWERK, json("job-open.json"));
        return ALPWERK;
    }

    @Override
    protected String givenTakenDownVacancy() {
        givenJobResponse(KORNHAUS, json("job-closed.json"));
        return KORNHAUS;
    }

    @Override
    protected String townOfTheSite() {
        return "Zürich";
    }

    @Override
    protected URI givenSearchOfJavaInTownOfTheSite() {
        givenListResponse(json("jobs-light.json"));
        return URI.create("https://swissdevjobs.ch/api/jobsLight");
    }

    @Override
    protected SearchQuery givenSearchBlocked() {
        givenListResponse(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        return JAVA;
    }

    @Override
    protected SearchQuery givenSearchBlockedWithRetryAfter(String retryAfter) {
        givenListResponse(withStatus(HttpStatus.TOO_MANY_REQUESTS).header(HttpHeaders.RETRY_AFTER, retryAfter));
        return JAVA;
    }

    @Override
    protected String givenVacancyBlocked() {
        givenJobResponse(ALPWERK, withStatus(HttpStatus.FORBIDDEN));
        return ALPWERK;
    }

    @Override
    protected SearchQuery givenSearchOfUnknownShape() {
        givenListResponse(withSuccess("{\"error\": \"maintenance\"}", MediaType.APPLICATION_JSON));
        return JAVA;
    }

    @Test
    void defaultConfig_hasNoKeywordsAndReadsOnePageASearch() {
        assertThat(source.defaultConfig()).satisfies(config -> {
            assertThat(config.keywords()).isEmpty();
            assertThat(config.limits()).isEqualTo(new SourceLimits(1, 100, 1000, 60, 200));
        });
    }

    @Nested
    class Search {

        static Stream<Arguments> queries() {
            return Stream.of(
                    Arguments.of("java", null, List.of(ALPWERK, AAREHOF, LIMMAT)),
                    Arguments.of("JAVA", null, List.of(ALPWERK, AAREHOF, LIMMAT)),
                    Arguments.of("devops", null, List.of(ALPWERK, GLATTAL, AAREHOF)),
                    Arguments.of("spring boot", null, List.of(ALPWERK, AAREHOF)),
                    Arguments.of("java", "Bern", List.of(AAREHOF)),
                    Arguments.of("java", "Zug", List.of(ALPWERK)),
                    Arguments.of("java", "Zürich", List.of(LIMMAT)),
                    Arguments.of("java", "Geneva", List.of()),
                    Arguments.of("jav", null, List.of()),
                    Arguments.of("javascript", null, List.of()));
        }

        @ParameterizedTest
        @MethodSource("queries")
        void search_query_keepsPostingsWithTheTechnologyInTheCityNewestFirst(
                String keywords, String location, List<String> expected) {
            givenListResponse(json("jobs-light.json"));

            SearchPage page = source.search(new SearchQuery(keywords, location), DAY, 0);

            assertThat(page.cards()).extracting(VacancyCard::externalId).containsExactlyElementsOf(expected);
        }

        @Test
        void search_firstPage_requestsTheWholeList() {
            server.expect(requestTo(LIST_URL)).andExpect(method(HttpMethod.GET)).andRespond(json("jobs-light.json"));

            source.search(JAVA, DAY, 0);

            server.verify();
        }

        @Test
        void search_firstPage_isTheLast() {
            givenListResponse(json("jobs-light.json"));

            SearchPage page = source.search(JAVA, DAY, 0);

            assertThat(page.last()).isTrue();
        }

        @Test
        void search_posting_mapsToCard() {
            givenListResponse(json("jobs-light.json"));

            SearchPage page = source.search(JAVA, DAY, 0);

            assertThat(page.cards())
                    .first()
                    .isEqualTo(VacancyCardFixture.create()
                            .withSource("swissdevjobs")
                            .withExternalId(ALPWERK)
                            .withUrl("https://swissdevjobs.ch/jobs/" + ALPWERK)
                            .withRole("Cloud Engineer Kubernetes (m/w/d)")
                            .withCompany("Alpwerk Software AG")
                            .withCity("Cham")
                            .withPostedAt(LocalDate.of(2026, 11, 19))
                            .withAttrs(new Attrs(100000, 120000, "CHF", "German", "hybrid", "Full-Time"))
                            .withLogoUrl(
                                    "https://static.swissdevjobs.ch/logo-images/alpwerk-software-ag-logo-1000000000001.jpg")
                            .build());
        }

        @Test
        void search_secondPage_isEmptyWithoutRequest() {
            server.expect(never(), anything());

            SearchPage page = source.search(JAVA, DAY, 1);

            assertThat(page).satisfies(answer -> {
                assertThat(answer.cards()).isEmpty();
                assertThat(answer.last()).isTrue();
            });
        }

        static Stream<Arguments> titlesAsTheSiteGaveThem() {
            return Stream.of(
                    Arguments.of("Software Engineer - Solothurn", "Solothurn", "Software Engineer"),
                    Arguments.of("Java Software Engineer (a) - Bern", "Bern", "Java Software Engineer (a)"),
                    Arguments.of("(Senior) Solution Architect - Zürich", "Zürich", "(Senior) Solution Architect"),
                    Arguments.of(
                            "Senior Backend Engineer im Projektgeschäft ab 80% - Zürich",
                            "Zurich", "Senior Backend Engineer im Projektgeschäft ab 80%"),
                    Arguments.of(
                            "Team Lead Software Engineering - Logistics",
                            "Mägenwil",
                            "Team Lead Software Engineering - Logistics"),
                    Arguments.of(
                            "Software Engineer - ERP Integrations", "Zürich", "Software Engineer - ERP Integrations"),
                    Arguments.of(
                            "Senior Java Software Engineer (70 - 100%)",
                            "Bern", "Senior Java Software Engineer (70 - 100%)"),
                    Arguments.of("Software Engineer - Bern", "Solothurn", "Software Engineer - Bern"),
                    Arguments.of("Bern", "Bern", "Bern"));
        }

        @ParameterizedTest
        @MethodSource("titlesAsTheSiteGaveThem")
        void search_titleEndingInItsCity_dropsTheCity(String name, String city, String expected) {
            givenListResponse(withSuccess("""
                    [{"jobUrl": "Acme-Engineer", "name": "%s", "actualCity": "%s", "techCategory": "Java"}]""".formatted(name, city), MediaType.APPLICATION_JSON));

            SearchPage page = source.search(JAVA, DAY, 0);

            assertThat(page.cards()).extracting(VacancyCard::role).containsExactly(expected);
        }

        @Test
        void search_entryWithoutAddress_isSkipped() {
            givenListResponse(withSuccess("""
                    [{"name": "Java Engineer", "techCategory": "Java"},
                     {"jobUrl": "Acme-Java-Engineer", "name": "Java Engineer", "techCategory": "Java"},
                     {"jobUrl": "Acme-Lead", "name": " ", "techCategory": "Java"}]""", MediaType.APPLICATION_JSON));

            SearchPage page = source.search(JAVA, DAY, 0);

            assertThat(page.cards()).extracting(VacancyCard::externalId).containsExactly("Acme-Java-Engineer");
        }

        @Test
        void search_sameAddressTwice_givesOneCard() {
            givenListResponse(withSuccess("""
                    [{"jobUrl": "Acme-Java-Engineer", "name": "Java Engineer", "techCategory": "Java"},
                     {"jobUrl": "Acme-Java-Engineer", "name": "Java Engineer", "techCategory": "Java"}]""", MediaType.APPLICATION_JSON));

            SearchPage page = source.search(JAVA, DAY, 0);

            assertThat(page.cards()).extracting(VacancyCard::externalId).containsExactly("Acme-Java-Engineer");
        }

        @Test
        void search_negativePage_throwsIllegalArgument() {
            assertThatThrownBy(() -> source.search(JAVA, DAY, -1))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("page must not be negative");
        }
    }

    @Nested
    class FetchText {

        @Test
        void fetchText_openPosting_joinsTextFieldsInOrderWithLevelAndTypeLast() {
            givenJobResponse(ALPWERK, json("job-open.json"));

            String text = source.fetchText(ALPWERK).text();

            assertThat(text)
                    .startsWith("Position: Cloud Engineer Kubernetes\n")
                    .containsSubsequence(
                            "unabhängig von Alter, Geschlecht, Herkunft oder Hintergrund.\n"
                                    + "- Konzeption und Entwicklung skalierbarer",
                            "Best Practices\n- Fundierte Erfahrung in Java/Kotlin",
                            "- Verständnis von GitOps-Prinzipien")
                    .endsWith("- Teamgeist und kommunikative Fähigkeiten\n"
                            + "Experience level: Senior\nEmployment type: Full-Time");
        }

        @Test
        void fetchText_withoutText_takesTheEmployerPage() {
            givenJobResponse(ALPWERK, withSuccess("""
                    {"jobUrl": "%s", "isDisabledOrOutdated": false, "description": "", "redirectJobUrl": "%s",
                     "expLevel": "Senior"}""".formatted(ALPWERK, EMPLOYER_URL), MediaType.APPLICATION_JSON));
            server.expect(requestTo(EMPLOYER_URL))
                    .andRespond(withSuccess(
                            "<html><body><h1>Cloud Engineer</h1><p>Build our platform.</p></body></html>",
                            MediaType.TEXT_HTML));

            String text = source.fetchText(ALPWERK).text();

            assertThat(text).isEqualTo("Cloud Engineer\nBuild our platform.\nExperience level: Senior");
        }

        @Test
        void fetchText_withoutTextAndEmployerPage_throwsSourceException() {
            givenJobResponse(ALPWERK, withSuccess("""
                    {"jobUrl": "%s", "isDisabledOrOutdated": false, "description": " "}""".formatted(ALPWERK), MediaType.APPLICATION_JSON));

            assertThatThrownBy(() -> source.fetchText(ALPWERK))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("no text");
        }

        @Test
        void fetchText_answerOfAnotherPosting_throwsSourceException() {
            givenJobResponse(ALPWERK, json("job-closed.json"));

            assertThatThrownBy(() -> source.fetchText(ALPWERK))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("another posting");
        }

        @ParameterizedTest
        @EnumSource(
                value = HttpStatus.class,
                names = {"NOT_FOUND", "GONE"})
        void fetchText_postingGone_throwsVacancyNotFound(HttpStatus status) {
            givenJobResponse(ALPWERK, plainError(status));

            assertThatThrownBy(() -> source.fetchText(ALPWERK)).isInstanceOf(VacancyNotFoundException.class);
        }
    }

    @Nested
    class IsOpen {

        @ParameterizedTest
        @EnumSource(
                value = HttpStatus.class,
                names = {"NOT_FOUND", "GONE"})
        void isOpen_postingGone_returnsFalse(HttpStatus status) {
            givenJobResponse(ALPWERK, plainError(status));

            assertThat(source.isOpen(ALPWERK)).isFalse();
        }

        @Test
        void isOpen_answerWithoutMark_throwsSourceException() {
            givenJobResponse(ALPWERK, withSuccess("""
                    {"jobUrl": "%s", "description": "Text"}""".formatted(ALPWERK), MediaType.APPLICATION_JSON));

            assertThatThrownBy(() -> source.isOpen(ALPWERK))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("cannot tell");
        }

        @Test
        void isOpen_answerOfAnotherPosting_throwsSourceException() {
            givenJobResponse(ALPWERK, json("job-closed.json"));

            assertThatThrownBy(() -> source.isOpen(ALPWERK)).isExactlyInstanceOf(SourceException.class);
        }
    }

    @Nested
    class Failures {

        static Stream<Arguments> statuses() {
            return Stream.of(
                    Arguments.of(HttpStatus.TOO_MANY_REQUESTS, SourceBlockedException.class),
                    Arguments.of(HttpStatus.FORBIDDEN, SourceBlockedException.class),
                    Arguments.of(HttpStatus.INTERNAL_SERVER_ERROR, SourceUnavailableException.class),
                    Arguments.of(HttpStatus.SERVICE_UNAVAILABLE, SourceUnavailableException.class),
                    Arguments.of(HttpStatus.NOT_FOUND, SourceException.class),
                    Arguments.of(HttpStatus.FOUND, SourceException.class));
        }

        @ParameterizedTest
        @MethodSource("statuses")
        void search_errorStatus_throwsMatchingException(HttpStatus status, Class<? extends SourceException> expected) {
            givenListResponse(withStatus(status));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0))
                    .isExactlyInstanceOf(expected)
                    .hasMessageContaining("HTTP " + status.value());
        }

        @Test
        void search_captchaPage_throwsBlocked() {
            givenListResponse(
                    withSuccess("<html><body>Please solve the CAPTCHA to continue</body></html>", MediaType.TEXT_HTML));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0)).isInstanceOf(SourceBlockedException.class);
        }

        @Test
        void search_timeout_throwsUnavailable() {
            givenListResponse(withException(new SocketTimeoutException("Read timed out")));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0)).isInstanceOf(SourceUnavailableException.class);
        }

        @Test
        void fetchText_serverError_throwsUnavailable() {
            givenJobResponse(ALPWERK, withStatus(HttpStatus.BAD_GATEWAY));

            assertThatThrownBy(() -> source.fetchText(ALPWERK)).isInstanceOf(SourceUnavailableException.class);
        }
    }

    private void givenListResponse(ResponseCreator response) {
        server.expect(requestTo(LIST_URL)).andRespond(response);
    }

    private void givenJobResponse(String jobUrl, ResponseCreator response) {
        server.expect(requestTo(JOB_URL + jobUrl)).andRespond(response);
    }

    private static ResponseCreator plainError(HttpStatus status) {
        return withStatus(status).contentType(MediaType.TEXT_PLAIN).body(status.getReasonPhrase());
    }

    private static ResponseCreator json(String fixture) {
        return withSuccess(new ClassPathResource("swissdevjobs/" + fixture), MediaType.APPLICATION_JSON);
    }
}
