package io.github.akolpako.jobscrawler.adapter.out.source.jobsch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.akolpako.jobscrawler.adapter.out.source.EmployerPage;
import io.github.akolpako.jobscrawler.adapter.out.source.SentRequests;
import io.github.akolpako.jobscrawler.adapter.out.source.VacancySourceContract;
import io.github.akolpako.jobscrawler.application.port.out.collect.PostingText;
import io.github.akolpako.jobscrawler.application.port.out.collect.SearchPage;
import io.github.akolpako.jobscrawler.application.port.out.collect.SiteAnswer;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceUnavailableException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancyNotFoundException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.domain.config.SearchQuery;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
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

class JobsChSourceTest extends VacancySourceContract {

    private static final String SEARCH_URL =
            "https://www.jobs.ch/api/v1/public/search?query=java&rows=20&page=1&sort=date";
    private static final String JOB_URL = "https://www.jobs.ch/api/v1/public/search/job/";
    private static final Duration DAY = Duration.ofDays(1);
    private static final SearchQuery JAVA = new SearchQuery("java", null);
    private static final String JOB_ID = "3f2b8c1e-7d4a-4e5b-9c6d-1a2b3c4d5e6f";
    private static final String EMPLOYER_URL = "https://careers.example.com/jobs/42";
    private static final String INVITATION = "<html><body><p>Please apply through our online form.</p></body></html>";
    private static final String HIDDEN_COMPANY_JOB_ID = "8e7d6c5b-4a39-4281-b7f6-e5d4c3b2a190";

    private final SentRequests sent = new SentRequests();
    private final RestClient.Builder builder = RestClient.builder().requestInterceptor(sent);
    private final MockRestServiceServer server =
            MockRestServiceServer.bindTo(builder).build();
    private final JobsChSource source = new JobsChSource(builder, new EmployerPage(builder), CLOCK);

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
        return Optional.of(URI.create("https://www.jobs.ch/en/terms/"));
    }

    @Override
    protected SearchQuery givenSearchWithCards() {
        givenSearchResponse(json("search-first-page.json"));
        return JAVA;
    }

    @Override
    protected String givenOpenVacancy() {
        givenJobResponse(json("job-detail.json"));
        return JOB_ID;
    }

    @Override
    protected String givenTakenDownVacancy() {
        givenJobResponse(withStatus(HttpStatus.NOT_FOUND)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ClassPathResource("jobsch/job-not-found.json")));
        return JOB_ID;
    }

    @Override
    protected String townOfTheSite() {
        return "Zürich";
    }

    @Override
    protected URI givenSearchOfJavaInTownOfTheSite() {
        String address =
                "https://www.jobs.ch/api/v1/public/search?query=java&location=Z%C3%BCrich&rows=20&page=1&sort=date";
        server.expect(requestTo(address)).andRespond(json("search-first-page.json"));
        return URI.create(address);
    }

    @Override
    protected SearchQuery givenSearchBlocked() {
        givenSearchResponse(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        return JAVA;
    }

    @Override
    protected SearchQuery givenSearchBlockedWithRetryAfter(String retryAfter) {
        givenSearchResponse(withStatus(HttpStatus.TOO_MANY_REQUESTS).header(HttpHeaders.RETRY_AFTER, retryAfter));
        return JAVA;
    }

    @Override
    protected String givenVacancyBlocked() {
        givenJobResponse(withStatus(HttpStatus.FORBIDDEN));
        return JOB_ID;
    }

    @Override
    protected SearchQuery givenSearchOfUnknownShape() {
        givenSearchResponse(withSuccess("""
                {"current_page": 1, "num_pages": 1, "documents": []}""", MediaType.APPLICATION_JSON));
        return JAVA;
    }

    @Test
    void search_postingsWithoutPlace_haveNoCity() {
        givenSearchResponse(json("search-without-place.json"));

        SearchPage page = source.search(JAVA, DAY, 0);

        assertThat(page.cards()).hasSize(3).extracting(VacancyCard::city).containsOnlyNulls();
    }

    @Test
    void defaultConfig_hasNoKeywords() {
        assertThat(source.defaultConfig().keywords()).isEmpty();
    }

    @Nested
    class Search {

        @ParameterizedTest
        @CsvSource(
                nullValues = "null",
                value = {
                    "java, null, 0, https://www.jobs.ch/api/v1/public/search?query=java&rows=20&page=1&sort=date",
                    "spring boot, null, 2, https://www.jobs.ch/api/v1/public/search?query=spring%20boot&rows=20&page=3&sort=date",
                    "c++, Bern, 0, https://www.jobs.ch/api/v1/public/search?query=c%2B%2B&location=Bern&rows=20&page=1&sort=date"
                })
        void search_query_requestsOneBasedPageNewestFirst(String keywords, String location, int page, String url) {
            server.expect(requestTo(url))
                    .andExpect(method(HttpMethod.GET))
                    .andRespond(json("search-past-last-page.json"));

            source.search(new SearchQuery(keywords, location), DAY, page);

            server.verify();
        }

        @Test
        void search_firstPage_mapsDocumentToCard() {
            givenSearchResponse(json("search-first-page.json"));

            SearchPage page = source.search(JAVA, DAY, 0);

            assertThat(page.cards())
                    .first()
                    .isEqualTo(VacancyCardFixture.create()
                            .withExternalId(JOB_ID)
                            .withUrl("https://www.jobs.ch/en/vacancies/detail/" + JOB_ID + "/")
                            .withRole("Senior Java Engineer (80-100%)")
                            .withCompany("Example Systems AG")
                            .withPostedAt(LocalDate.of(2026, 10, 30))
                            .withAttrs(new Attrs(null, null, null, "de: Native language, en: Fluent", null, null))
                            .build());
        }

        @Test
        void search_hiddenCompany_returnsNullCompany() {
            givenSearchResponse(json("search-first-page.json"));

            SearchPage page = source.search(JAVA, DAY, 0);

            assertThat(page.cards())
                    .filteredOn(card -> card.externalId().equals(HIDDEN_COMPANY_JOB_ID))
                    .singleElement()
                    .extracting(VacancyCard::company)
                    .isNull();
        }

        @Test
        void search_noLanguageSkills_returnsNoAttrs() {
            givenSearchResponse(json("search-first-page.json"));

            SearchPage page = source.search(JAVA, DAY, 0);

            assertThat(page.cards())
                    .filteredOn(card -> card.externalId().equals(HIDDEN_COMPANY_JOB_ID))
                    .singleElement()
                    .extracting(VacancyCard::attrs)
                    .isEqualTo(Attrs.NONE);
        }

        @ParameterizedTest
        @CsvSource({
            "3f2b8c1e-7d4a-4e5b-9c6d-1a2b3c4d5e6f, 2026-10-30",
            "8e7d6c5b-4a39-4281-b7f6-e5d4c3b2a190, 2026-11-13",
            "c0ffee00-1234-4abc-8def-0123456789ab, 2026-11-13"
        })
        void search_publicationDates_postedAtIsFirstPublicationDayInSwitzerland(String jobId, LocalDate postedAt) {
            givenSearchResponse(json("search-first-page.json"));

            SearchPage page = source.search(JAVA, DAY, 0);

            assertThat(page.cards())
                    .extracting(VacancyCard::externalId, VacancyCard::postedAt)
                    .contains(tuple(jobId, postedAt));
        }

        @ParameterizedTest
        @CsvSource({"search-first-page.json, false", "search-last-page.json, true", "search-past-last-page.json, true"})
        void search_page_tellsWhetherItIsLast(String fixture, boolean last) {
            givenSearchResponse(json(fixture));

            SearchPage page = source.search(JAVA, DAY, 0);

            assertThat(page.last()).isEqualTo(last);
        }

        @Test
        void search_negativePage_isRejected() {
            assertThatThrownBy(() -> source.search(JAVA, DAY, -1))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("page must not be negative");
        }
    }

    @Nested
    class FetchText {

        @Test
        void fetchText_posting_givesNoFactsWithText() {
            givenJobResponse(json("job-detail.json"));

            PostingText posting = source.fetchText(JOB_ID);

            assertThat(posting.attrs()).isEqualTo(Attrs.NONE);
        }

        @Test
        void fetchText_standardTemplate_givesLogoOfTheImageStore() {
            givenJobResponse(json("job-detail.json"));

            PostingText posting = source.fetchText(JOB_ID);

            assertThat(posting.logoUrl())
                    .isEqualTo("https://media.jobs.ch/images/00000000-0000-0000-0000-000000000000");
        }

        @Test
        void fetchText_templateWithoutImageOfTheStore_givesNoLogo() {
            givenJobResponse(withSuccess(
                    jsonText("job-detail.json").replace("https://media.jobs.ch/images/", "https://cdn.example.org/"),
                    MediaType.APPLICATION_JSON));

            PostingText posting = source.fetchText(JOB_ID);

            assertThat(posting.logoUrl()).isNull();
        }

        @Test
        void fetchText_standardTemplate_returnsPlainText() {
            givenJobResponse(json("job-detail.json"));

            String text = source.fetchText(JOB_ID).text();

            assertThat(text).isEqualTo("""
                    Senior Java Engineer (80-100%)
                    Example Systems AG builds ticketing software for public transport. \
                    For our team in Bern we are looking for a
                    Senior Java Engineer (80-100%)
                    Your tasks
                    - Design and build services with Java 21 and Spring Boot
                    - Own the delivery pipeline of your team
                    Your profile
                    - 5+ years with Java; C++ is a plus
                    - Fluent German and English
                    - Kafka
                    - PostgreSQL
                    Questions? Write to jobs@example.com.
                    - Example Street 1 3000 Bern""");
        }

        @Test
        void fetchText_blankTemplate_usesTemplateText() {
            givenJobResponse(withSuccess("""
                    {"template": " ", "template_text": "<p>Short text</p>"}""", MediaType.APPLICATION_JSON));

            String text = source.fetchText(JOB_ID).text();

            assertThat(text).isEqualTo("Short text");
        }

        @Test
        void fetchText_noText_throwsSourceException() {
            givenJobResponse(withSuccess("""
                    {"template": "<html><body></body></html>", "template_text": null}""", MediaType.APPLICATION_JSON));

            assertThatThrownBy(() -> source.fetchText(JOB_ID))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("no text");
        }

        @Test
        void fetchText_shortTemplateWithEmployerLink_takesTheEmployerPage() {
            givenJobResponse(invitationTo(EMPLOYER_URL));
            server.expect(requestTo(EMPLOYER_URL))
                    .andRespond(withSuccess(
                            "<html><body><h1>Senior Java Engineer</h1><p>Build our ticketing platform.</p></body></html>",
                            MediaType.TEXT_HTML));

            String text = source.fetchText(JOB_ID).text();

            assertThat(text).isEqualTo("Senior Java Engineer\nBuild our ticketing platform.");
        }

        @Test
        void session_textOfTheEmployerPage_reportsTheAnswerOfTheSiteOnly() {
            givenJobResponse(invitationTo(EMPLOYER_URL));
            server.expect(requestTo(EMPLOYER_URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

            source.session(heard).fetchText(JOB_ID);

            assertThat(heard.answers()).containsExactly(SiteAnswer.of(200, null));
        }

        @Test
        void fetchText_employerPageShorterThanTemplate_keepsTheTemplate() {
            givenJobResponse(invitationTo(EMPLOYER_URL));
            server.expect(requestTo(EMPLOYER_URL))
                    .andRespond(withSuccess("<html><body><p>Apply</p></body></html>", MediaType.TEXT_HTML));

            String text = source.fetchText(JOB_ID).text();

            assertThat(text).isEqualTo("Please apply through our online form.");
        }

        @ParameterizedTest
        @MethodSource("employerFailures")
        void fetchText_employerPageFails_keepsTheShortText(ResponseCreator employerAnswer) {
            givenJobResponse(invitationTo(EMPLOYER_URL));
            server.expect(requestTo(EMPLOYER_URL)).andRespond(employerAnswer);

            String text = source.fetchText(JOB_ID).text();

            assertThat(text).isEqualTo("Please apply through our online form.");
        }

        static Stream<ResponseCreator> employerFailures() {
            return Stream.of(
                    withStatus(HttpStatus.TOO_MANY_REQUESTS),
                    withStatus(HttpStatus.SERVICE_UNAVAILABLE),
                    withSuccess("{}", MediaType.APPLICATION_JSON));
        }

        @Test
        void fetchText_emptyTextAndEmployerPageFails_throwsNoText() {
            givenJobResponse(withSuccess("""
                    {"template": "", "is_active": true, "external_url": "%s"}""".formatted(EMPLOYER_URL), MediaType.APPLICATION_JSON));
            server.expect(requestTo(EMPLOYER_URL)).andRespond(withStatus(HttpStatus.BAD_GATEWAY));

            assertThatThrownBy(() -> source.fetchText(JOB_ID))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("response has no text");
        }

        @Test
        void fetchText_fullTemplateWithEmployerLink_asksNothingElse() {
            givenJobResponse(withSuccess("""
                    {"template": "<p>%s</p>", "external_url": "%s"}""".formatted("Java ".repeat(200), EMPLOYER_URL), MediaType.APPLICATION_JSON));

            source.fetchText(JOB_ID);

            server.verify();
        }

        @ParameterizedTest
        @EnumSource(
                value = HttpStatus.class,
                names = {"NOT_FOUND", "GONE"})
        void fetchText_vacancyGone_throwsVacancyNotFound(HttpStatus status) {
            givenJobResponse(withStatus(status)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new ClassPathResource("jobsch/job-not-found.json")));

            assertThatThrownBy(() -> source.fetchText(JOB_ID)).isInstanceOf(VacancyNotFoundException.class);
        }

        @Test
        void fetchText_inactiveVacancy_throwsVacancyNotFound() {
            givenJobResponse(madeUpInactiveAnswer());

            assertThatThrownBy(() -> source.fetchText(JOB_ID))
                    .isInstanceOf(VacancyNotFoundException.class)
                    .hasMessageContaining("no longer active");
        }
    }

    @Nested
    class IsOpen {

        @Test
        void isOpen_activeVacancy_returnsTrue() {
            givenJobResponse(json("job-detail.json"));

            assertThat(source.isOpen(JOB_ID)).isTrue();
        }

        @ParameterizedTest
        @EnumSource(
                value = HttpStatus.class,
                names = {"NOT_FOUND", "GONE"})
        void isOpen_vacancyGone_returnsFalse(HttpStatus status) {
            givenJobResponse(withStatus(status)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new ClassPathResource("jobsch/job-not-found.json")));

            assertThat(source.isOpen(JOB_ID)).isFalse();
        }

        @Test
        void isOpen_inactiveVacancy_returnsFalse() {
            givenJobResponse(madeUpInactiveAnswer());

            assertThat(source.isOpen(JOB_ID)).isFalse();
        }

        @Test
        void isOpen_serverError_throwsUnavailable() {
            givenJobResponse(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

            assertThatThrownBy(() -> source.isOpen(JOB_ID)).isInstanceOf(SourceUnavailableException.class);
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
                    Arguments.of(HttpStatus.UNPROCESSABLE_CONTENT, SourceException.class),
                    Arguments.of(HttpStatus.NOT_FOUND, SourceException.class),
                    Arguments.of(HttpStatus.FOUND, SourceException.class));
        }

        @ParameterizedTest
        @MethodSource("statuses")
        void search_errorStatus_throwsMatchingException(HttpStatus status, Class<? extends SourceException> expected) {
            givenSearchResponse(withStatus(status));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0))
                    .isExactlyInstanceOf(expected)
                    .hasMessageContaining("HTTP " + status.value());
        }

        @Test
        void search_captchaPage_throwsBlocked() {
            givenSearchResponse(
                    withSuccess("<html><body>Please solve the CAPTCHA to continue</body></html>", MediaType.TEXT_HTML));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0)).isInstanceOf(SourceBlockedException.class);
        }

        @Test
        void search_timeout_throwsUnavailable() {
            givenSearchResponse(withException(new SocketTimeoutException("Read timed out")));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0)).isInstanceOf(SourceUnavailableException.class);
        }

        @Test
        void search_malformedJson_throwsSourceException() {
            givenSearchResponse(withSuccess("{\"documents\": [", MediaType.APPLICATION_JSON));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0)).isExactlyInstanceOf(SourceException.class);
        }

        @Test
        void search_documentWithoutTitle_throwsSourceException() {
            givenSearchResponse(withSuccess("""
                    {"total_hits": 1, "current_page": 1, "num_pages": 1, "documents": [{"job_id": "%s"}]}""".formatted(JOB_ID), MediaType.APPLICATION_JSON));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("title is missing");
        }
    }

    private void givenSearchResponse(ResponseCreator response) {
        server.expect(requestTo(SEARCH_URL)).andRespond(response);
    }

    private void givenJobResponse(ResponseCreator response) {
        server.expect(requestTo(JOB_URL + JOB_ID)).andRespond(response);
    }

    private static ResponseCreator invitationTo(String externalUrl) {
        return withSuccess("""
                {"template": "%s", "is_active": true, "external_url": "%s"}""".formatted(INVITATION, externalUrl), MediaType.APPLICATION_JSON);
    }

    private static ResponseCreator madeUpInactiveAnswer() {
        return withSuccess("""
                {"template": "<html><body><p>Senior Java Engineer</p></body></html>", "is_active": false,
                 "publication_end_date": "2026-11-30"}""", MediaType.APPLICATION_JSON);
    }

    private static ResponseCreator json(String fixture) {
        return withSuccess(new ClassPathResource("jobsch/" + fixture), MediaType.APPLICATION_JSON);
    }

    private static String jsonText(String fixture) {
        try {
            return new ClassPathResource("jobsch/" + fixture).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
