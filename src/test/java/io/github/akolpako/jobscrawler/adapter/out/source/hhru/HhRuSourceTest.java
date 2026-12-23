package io.github.akolpako.jobscrawler.adapter.out.source.hhru;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.akolpako.jobscrawler.adapter.out.source.SentRequests;
import io.github.akolpako.jobscrawler.adapter.out.source.VacancySourceContract;
import io.github.akolpako.jobscrawler.application.port.out.collect.PostingText;
import io.github.akolpako.jobscrawler.application.port.out.collect.SearchPage;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceUnavailableException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancyNotFoundException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.domain.config.SearchQuery;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

class HhRuSourceTest extends VacancySourceContract {

    private static final String SEARCH_URL =
            "https://hh.ru/search/vacancy?text=java&area=113&order_by=publication_time&search_period=1&page=0";
    private static final Duration DAY = Duration.ofDays(1);
    private static final SearchQuery JAVA = new SearchQuery("java", null);
    private static final String OPEN_ID = "100000001";
    private static final String OPEN_URL = "https://hh.ru/vacancy/" + OPEN_ID;
    private static final MediaType HTML_UTF8 = MediaType.parseMediaType("text/html; charset=UTF-8");

    private final SentRequests sent = new SentRequests();
    private final RestClient.Builder builder = RestClient.builder().requestInterceptor(sent);
    private final MockRestServiceServer server =
            MockRestServiceServer.bindTo(builder).build();
    private final HhRuSource source = new HhRuSource(builder, CLOCK);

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
        return Map.of("Accept", "text/html", "User-Agent", "jobs-crawler");
    }

    @Override
    protected Optional<URI> expectedTermsUrl() {
        return Optional.of(URI.create("https://hh.ru/terms"));
    }

    @Override
    protected SearchQuery givenSearchWithCards() {
        givenAnswer(SEARCH_URL, html("search-first-page.html"));
        return JAVA;
    }

    @Override
    protected String givenOpenVacancy() {
        givenAnswer(OPEN_URL, html("vacancy-open.html"));
        return OPEN_ID;
    }

    @Override
    protected String givenTakenDownVacancy() {
        givenAnswer(
                OPEN_URL,
                withStatus(HttpStatus.NOT_FOUND)
                        .contentType(HTML_UTF8)
                        .body(new ClassPathResource("hhru/vacancy-not-found.html")));
        return OPEN_ID;
    }

    @Override
    protected String townOfTheSite() {
        return "Москва";
    }

    @Override
    protected URI givenSearchOfJavaInTownOfTheSite() {
        String address = searchUrlOfRegion(1);
        givenAnswer(address, html("search-moscow.html"));
        return URI.create(address);
    }

    @Override
    protected SearchQuery givenSearchBlocked() {
        givenAnswer(SEARCH_URL, withStatus(HttpStatus.FORBIDDEN));
        return JAVA;
    }

    @Override
    protected SearchQuery givenSearchBlockedWithRetryAfter(String retryAfter) {
        givenAnswer(SEARCH_URL, withStatus(HttpStatus.TOO_MANY_REQUESTS).header(HttpHeaders.RETRY_AFTER, retryAfter));
        return JAVA;
    }

    @Override
    protected String givenVacancyBlocked() {
        givenAnswer(OPEN_URL, withStatus(HttpStatus.FORBIDDEN));
        return OPEN_ID;
    }

    @Override
    protected SearchQuery givenSearchOfUnknownShape() {
        givenAnswer(SEARCH_URL, html("not-a-result.html"));
        return JAVA;
    }

    @Test
    void defaultConfig_isOffWithTheLimitsOfAGuardedSite() {
        assertThat(source.defaultConfig().enabled()).isFalse();
        assertThat(source.defaultConfig().limits())
                .extracting("pagesPerQuery", "textsPerRun", "pauseMs", "minIntervalMinutes", "requestsPerDay")
                .containsExactly(2, 20, 5000L, 60, 200);
    }

    @Test
    void countries_isRussia() {
        assertThat(source.countries()).containsExactly("RU");
    }

    private void givenAnswer(String url, ResponseCreator answer) {
        server.expect(requestTo(url)).andExpect(method(HttpMethod.GET)).andRespond(answer);
    }

    private static String searchUrlOfRegion(int number) {
        return SEARCH_URL.replace("area=113", "area=" + number);
    }

    private static ResponseCreator html(String file) {
        return withSuccess(new ClassPathResource("hhru/" + file), HTML_UTF8);
    }

    private static ResponseCreator htmlWith(String file, String part, String replacement) throws IOException {
        String page = new ClassPathResource("hhru/" + file).getContentAsString(UTF_8);
        assertThat(page).contains(part);
        return withSuccess(page.replace(part, replacement), HTML_UTF8);
    }

    private static ResponseCreator redirect(String location) {
        return withStatus(HttpStatus.FOUND).header(HttpHeaders.LOCATION, location);
    }

    private SearchPage searchMadeUpPage() {
        givenAnswer(SEARCH_URL, html("search-made-up.html"));
        return source.search(JAVA, DAY, 0);
    }

    private static VacancyCard cardWithId(SearchPage page, String externalId) {
        return page.cards().stream()
                .filter(card -> card.externalId().equals(externalId))
                .findFirst()
                .orElseThrow();
    }

    @Nested
    class Locations {

        @ParameterizedTest
        @CsvSource({
            "Россия, 113",
            "Russia, 113",
            "Москва, 1",
            "москва, 1",
            "г. Москва, 1",
            "Moscou, 1",
            "Moscow, 1",
            "Санкт-Петербург, 2",
            "санкт петербург, 2",
            "СПб, 2",
            "Saint Petersburg, 2",
            "St. Petersburg, 2",
            "Московская область, 2019",
            "Московская обл., 2019",
            "Подмосковье, 2019",
            "Moscow Oblast, 2019",
            "Moscow Region, 2019",
            "Республика Татарстан, 1624",
            "Tatarstan, 1624",
            "Свердловская область, 1261",
            "Sverdlovsk Oblast, 1261",
            "Краснодарский край, 1438",
            "Krasnodar Krai, 1438"
        })
        void search_regionAsUsersWriteIt_sendsItsNumber(String location, int number) {
            givenAnswer(searchUrlOfRegion(number), html("search-empty.html"));

            source.search(new SearchQuery("java", location), DAY, 0);

            server.verify();
        }

        @ParameterizedTest
        @ValueSource(strings = {"Россия", "Russia", "Москва", "Saint Petersburg", "Московская область"})
        void locationRefusal_placeTheSiteSearches_isEmpty(String location) {
            assertThat(source.locationRefusal(location)).isEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {"Химки", "Самара", "Берлин", "Switzerland"})
        void locationRefusal_placeTheSiteDoesNotKnow_saysWhatToEnter(String location) {
            assertThat(source.locationRefusal(location))
                    .get()
                    .extracting(message -> message.in(MainLanguage.EN))
                    .isEqualTo("hh.ru searches in all of Russia, in Moscow, in Saint Petersburg or in one of the"
                            + " regions the program knows by name, not in '" + location
                            + "'. For any other place enter Russia");
        }

        @ParameterizedTest
        @ValueSource(strings = {"Химки", "Switzerland"})
        void search_placeTheSiteDoesNotKnow_throwsWithoutRequest(String location) {
            SearchQuery query = new SearchQuery("java", location);

            assertThatThrownBy(() -> source.search(query, DAY, 0))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("not in '" + location + "'");
            assertThat(sent.uris()).isEmpty();
        }
    }

    @Nested
    class SearchAddress {

        @Test
        void search_secondPage_asksPageOne() {
            givenAnswer(SEARCH_URL.replace("page=0", "page=1"), html("search-second-page.html"));

            source.search(JAVA, DAY, 1);

            server.verify();
        }

        @ParameterizedTest
        @CsvSource({"PT1H, 1", "P1D, 1", "PT25H, 2", "P7D, 7"})
        void search_period_isRoundedUpToDays(Duration period, int days) {
            givenAnswer(SEARCH_URL.replace("search_period=1", "search_period=" + days), html("search-first-page.html"));

            source.search(JAVA, period, 0);

            server.verify();
        }

        @Test
        void search_keywordsWithSigns_areEncoded() {
            givenAnswer(
                    SEARCH_URL.replace("text=java", "text=c%2B%2B%20%26%20%D1%81%D0%B8"), html("search-empty.html"));

            source.search(new SearchQuery("c++ & си", null), DAY, 0);

            server.verify();
        }
    }

    @Nested
    class Cards {

        @Test
        void search_firstPage_mapsTheCardWithTheSalaryPerYear() {
            givenAnswer(SEARCH_URL, html("search-first-page.html"));

            SearchPage page = source.search(JAVA, DAY, 0);

            assertThat(page.cards())
                    .first()
                    .isEqualTo(VacancyCardFixture.create()
                            .withSource("hhru")
                            .withExternalId(OPEN_ID)
                            .withUrl(OPEN_URL)
                            .withRole("Java-разработчик (выдуманный)")
                            .withCompany("ООО Пример Системы")
                            .withCity("Москва")
                            .withPostedAt(LocalDate.of(2026, 11, 21))
                            .withAttrs(new Attrs(2_400_000, 3_600_000, "RUB", null, "REMOTE, HYBRID", "FULL"))
                            .build());
        }

        @Test
        void search_cardWithoutPayAndWorkFormat_hasNeither() {
            givenAnswer(SEARCH_URL, html("search-first-page.html"));

            SearchPage page = source.search(JAVA, DAY, 0);

            assertThat(cardWithId(page, "100000003").attrs())
                    .isEqualTo(new Attrs(null, null, null, null, null, "PART"));
        }

        @Test
        void search_unreadableAndRepeatedCards_areLeftOut() {
            assertThat(searchMadeUpPage().cards())
                    .extracting(VacancyCard::externalId)
                    .containsExactly("200000001", "200000002", "200000003", "200000004", "200000005", "200000006");
        }

        @ParameterizedTest
        @ValueSource(strings = {"200000001", "200000003"})
        void search_payPerHourOrTooLarge_isNoSalary(String externalId) {
            assertThat(cardWithId(searchMadeUpPage(), externalId).attrs())
                    .isEqualTo(new Attrs(null, null, null, null, "REMOTE", "FULL"));
        }

        @Test
        void search_payInTheOldCodeOfTheBelarusianRouble_isInTheNewOne() {
            assertThat(cardWithId(searchMadeUpPage(), "200000002").attrs())
                    .isEqualTo(new Attrs(null, 60_000, "BYN", null, "REMOTE", "FULL"));
        }

        @Test
        void search_unknownTime_hasNoDate() {
            assertThat(cardWithId(searchMadeUpPage(), "200000004").postedAt()).isNull();
        }

        @Test
        void search_companyWithoutShownName_isTheOtherName() {
            assertThat(cardWithId(searchMadeUpPage(), "200000005").company()).isEqualTo("Небылица");
        }

        @Test
        void search_cardWithoutCompanyAndArea_hasNeither() {
            assertThat(cardWithId(searchMadeUpPage(), "200000006"))
                    .extracting(VacancyCard::company, VacancyCard::city)
                    .containsOnlyNulls();
        }

        @ParameterizedTest
        @CsvSource({"search-first-page.html, 0, false", "search-second-page.html, 1, true", "search-empty.html, 0, true"
        })
        void search_page_isLastWhenItReachesTheTotal(String file, int number, boolean last) {
            givenAnswer(SEARCH_URL.replace("page=0", "page=" + number), html(file));

            assertThat(source.search(JAVA, DAY, number).last()).isEqualTo(last);
        }

        @Test
        void search_nothingFound_hasNoCards() {
            givenAnswer(SEARCH_URL, html("search-empty.html"));

            assertThat(source.search(JAVA, DAY, 0).cards()).isEmpty();
        }

        @ParameterizedTest
        @CsvSource({
            "search-empty.html, &#34;totalResults&#34;: 0, &#34;totalResults&#34;: 12",
            "search-empty.html, &#34;totalResults&#34;, &#34;total&#34;",
            "search-empty.html, &#34;vacancies&#34;, &#34;items&#34;",
            "search-moscow.html, &#34;totalResults&#34;: 1, &#34;totalResults&#34;: 0",
            "search-moscow.html, &#34;vacancyId&#34;, &#34;id&#34;",
            "search-moscow.html, HH-Lux-InitialState, another-state"
        })
        void search_resultThatContradictsItselfOrLacksAPart_throwsRatherThanFindNothing(
                String file, String part, String replacement) throws IOException {
            givenAnswer(SEARCH_URL, htmlWith(file, part, replacement));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("not a search page");
        }
    }

    @Nested
    class Text {

        @Test
        void fetchText_openVacancy_isTheDescriptionWithSkillsAndPay() {
            givenOpenVacancy();

            String text = source.fetchText(OPEN_ID).text();

            assertThat(text.lines().map(String::strip).filter(line -> !line.isEmpty()))
                    .containsExactly(
                            "Выдуманный текст вакансии для проверки.",
                            "- Писать на Java & Spring;",
                            "- знать, что такое captcha.",
                            "Ключевые навыки: Java, Spring Boot",
                            "Зарплата: от 200000 до 300000 RUB в месяц, до вычета налогов");
        }

        @Test
        void fetchText_payPerHour_isOnlyInTheText() {
            givenAnswer(OPEN_URL, html("vacancy-hourly.html"));

            PostingText text = source.fetchText(OPEN_ID);

            assertThat(text.text())
                    .endsWith("Зарплата: от 1000 до 2000 RUB в час, на руки")
                    .doesNotContain("Ключевые навыки");
            assertThat(text.attrs()).isEqualTo(new Attrs(null, null, null, null, "REMOTE, HYBRID", "FULL"));
        }

        @Test
        void fetchText_monthlyPay_isPerYearInTheFacts() {
            givenOpenVacancy();

            assertThat(source.fetchText(OPEN_ID))
                    .extracting(PostingText::attrs, PostingText::logoUrl)
                    .containsExactly(new Attrs(2_400_000, 3_600_000, "RUB", null, "REMOTE, HYBRID", "FULL"), null);
        }

        @Test
        void fetchText_contactsOnThePage_areLeftOut() {
            givenOpenVacancy();

            assertThat(source.fetchText(OPEN_ID).toString()).doesNotContain("Выдуманный Контакт", "example.com");
        }

        @ParameterizedTest
        @CsvSource({
            "vacancy-without-description.html, has no text",
            "vacancy-skills-of-another-shape.html, key skills of an unknown shape",
            "vacancy-other.html, another vacancy",
            "not-a-result.html, not a vacancy page"
        })
        void fetchText_pageItDoesNotUnderstand_throws(String file, String reason) {
            givenAnswer(OPEN_URL, html(file));

            assertThatThrownBy(() -> source.fetchText(OPEN_ID))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining(reason);
        }

        @Test
        void fetchText_archivedVacancy_isNotFound() {
            givenAnswer(OPEN_URL, html("vacancy-archived.html"));

            assertThatThrownBy(() -> source.fetchText(OPEN_ID)).isInstanceOf(VacancyNotFoundException.class);
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "0", "-1", "12a", "../search", "https://example.com/1", "1234567890123456789"})
        void fetchText_notANumber_throwsWithoutRequest(String externalId) {
            assertThatThrownBy(() -> source.fetchText(externalId))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("not a number of a vacancy");
            assertThat(sent.uris()).isEmpty();
        }
    }

    @Nested
    class Openness {

        @Test
        void isOpen_archivedVacancy_returnsFalse() {
            givenAnswer(OPEN_URL, html("vacancy-archived.html"));

            assertThat(source.isOpen(OPEN_ID)).isFalse();
        }

        @Test
        void isOpen_gone_returnsFalse() {
            givenAnswer(OPEN_URL, withStatus(HttpStatus.GONE));

            assertThat(source.isOpen(OPEN_ID)).isFalse();
        }

        @ParameterizedTest
        @ValueSource(strings = {"vacancy-without-status.html", "vacancy-other.html", "not-a-result.html"})
        void isOpen_pageThatDoesNotSay_throwsRatherThanClose(String file) {
            givenAnswer(OPEN_URL, html(file));

            assertThatThrownBy(() -> source.isOpen(OPEN_ID)).isExactlyInstanceOf(SourceException.class);
        }

        @Test
        void isOpen_redirect_throwsRatherThanCloseAfterOneRequest() {
            givenAnswer(OPEN_URL, redirect("https://hh.ru/search/vacancy"));

            assertThatThrownBy(() -> source.isOpen(OPEN_ID))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("redirected to https://hh.ru/search/vacancy");
            assertThat(sent.uris()).hasSize(1);
        }
    }

    @Nested
    class Refusals {

        @ParameterizedTest
        @ValueSource(ints = {403, 429, 451})
        void search_refusal_isBlocked(int status) {
            givenAnswer(SEARCH_URL, withStatus(HttpStatus.valueOf(status)));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0)).isInstanceOf(SourceBlockedException.class);
        }

        @ParameterizedTest
        @ValueSource(strings = {"captcha.html", "ddos-guard.html"})
        void search_checkPageAnswered200_isBlocked(String file) {
            givenAnswer(SEARCH_URL, html(file));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0)).isInstanceOf(SourceBlockedException.class);
        }

        @ParameterizedTest
        @ValueSource(strings = {"captcha.html", "ddos-guard.html"})
        void isOpen_checkPageAnswered200_isBlocked(String file) {
            givenAnswer(OPEN_URL, html(file));

            assertThatThrownBy(() -> source.isOpen(OPEN_ID)).isInstanceOf(SourceBlockedException.class);
        }

        @ParameterizedTest
        @ValueSource(ints = {404, 503})
        void isOpen_checkPageWithAnErrorStatus_isBlocked(int status) {
            givenAnswer(
                    OPEN_URL,
                    withStatus(HttpStatus.valueOf(status))
                            .contentType(HTML_UTF8)
                            .body(new ClassPathResource("hhru/ddos-guard.html")));

            assertThatThrownBy(() -> source.isOpen(OPEN_ID)).isInstanceOf(SourceBlockedException.class);
        }

        @ParameterizedTest
        @ValueSource(strings = {"/account/captcha?backurl=x", "https://hh.ru/account/login?backurl=x"})
        void search_redirectToACheckOrALogin_isBlockedAfterOneRequest(String location) {
            givenAnswer(SEARCH_URL, redirect(location));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0)).isInstanceOf(SourceBlockedException.class);
            assertThat(sent.uris()).hasSize(1);
        }

        @Test
        void search_unavailableWithoutACheck_isUnavailable() {
            givenAnswer(SEARCH_URL, withStatus(HttpStatus.SERVICE_UNAVAILABLE).body("<html>down</html>"));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0)).isInstanceOf(SourceUnavailableException.class);
        }

        @Test
        void search_timeout_isUnavailable() {
            givenAnswer(SEARCH_URL, withException(new SocketTimeoutException("read timed out")));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0)).isInstanceOf(SourceUnavailableException.class);
        }

        @Test
        void search_notHtml_throws() {
            givenAnswer(SEARCH_URL, withSuccess("{}", MediaType.APPLICATION_JSON));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("not HTML");
        }

        @Test
        void search_bodyOverFourMegabytes_throws() {
            givenAnswer(SEARCH_URL, withSuccess(new byte[4 * 1024 * 1024 + 1], HTML_UTF8));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("too large");
        }

        @Test
        void search_otherClientError_throws() {
            givenAnswer(SEARCH_URL, withStatus(HttpStatus.NOT_FOUND));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0)).isExactlyInstanceOf(SourceException.class);
        }
    }
}
