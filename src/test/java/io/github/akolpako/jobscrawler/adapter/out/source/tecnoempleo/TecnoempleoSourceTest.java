package io.github.akolpako.jobscrawler.adapter.out.source.tecnoempleo;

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
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.domain.config.SearchQuery;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.place.GeoNamesTowns;
import io.github.akolpako.jobscrawler.domain.place.KnownRegion;
import io.github.akolpako.jobscrawler.domain.place.Regions;
import io.github.akolpako.jobscrawler.domain.place.Town;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard;
import java.io.IOException;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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

class TecnoempleoSourceTest extends VacancySourceContract {

    private static final String SEARCH_URL = "https://www.tecnoempleo.com/ofertas-trabajo/?te=java";
    private static final Duration DAY = Duration.ofDays(1);
    private static final SearchQuery JAVA = new SearchQuery("java", null);
    private static final String OPEN_ID = "desarrollador-java-ejemplo/java-spring/rf-0a1b2c3d4e5f60718293";
    private static final String OPEN_URL = "https://www.tecnoempleo.com/" + OPEN_ID;
    private static final String NUMBER = "rf-0a1b2c3d4e5f60718293";
    private static final MediaType HTML_UTF8 = MediaType.parseMediaType("text/html; charset=UTF-8");

    private final SentRequests sent = new SentRequests();
    private final RestClient.Builder builder = RestClient.builder().requestInterceptor(sent);
    private final MockRestServiceServer server =
            MockRestServiceServer.bindTo(builder).build();
    private final TecnoempleoSource source = new TecnoempleoSource(builder, CLOCK);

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
        return Optional.of(URI.create("https://www.tecnoempleo.com/politicaymarco.php"));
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
                withStatus(HttpStatus.NOT_FOUND).contentType(HTML_UTF8).body("<html></html>"));
        return OPEN_ID;
    }

    @Override
    protected String townOfTheSite() {
        return "Madrid";
    }

    @Override
    protected URI givenSearchOfJavaInTownOfTheSite() {
        String address = SEARCH_URL + "&pr=263";
        givenAnswer(address, html("search-last-page.html"));
        return URI.create(address);
    }

    @Override
    protected SearchQuery givenSearchBlocked() {
        givenAnswer(SEARCH_URL, withStatus(HttpStatus.TOO_MANY_REQUESTS));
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
    void defaultConfig_hasTheLimitsOfASmallSite() {
        assertThat(source.defaultConfig().limits())
                .extracting("pagesPerQuery", "textsPerRun", "pauseMs", "minIntervalMinutes", "requestsPerDay")
                .containsExactly(3, 100, 5000L, 60, 300);
    }

    @Test
    void countries_isSpain() {
        assertThat(source.countries()).containsExactly("ES");
    }

    private void givenAnswer(String url, ResponseCreator answer) {
        server.expect(requestTo(url)).andExpect(method(HttpMethod.GET)).andRespond(answer);
    }

    private static ResponseCreator madeUpPageWithSevillaAs(String place) throws IOException {
        String page = new ClassPathResource("tecnoempleo/search-made-up.html").getContentAsString(UTF_8);
        return withSuccess(page.replace("<b>Sevilla</b>", "<b>" + place + "</b>"), HTML_UTF8);
    }

    private static ResponseCreator html(String file) {
        return withSuccess(new ClassPathResource("tecnoempleo/" + file), HTML_UTF8);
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

    @ParameterizedTest
    @ValueSource(strings = {"null", "undefined"})
    void search_cardWithAWordForNoValueAsPlace_hasNoCity(String word) throws IOException {
        givenAnswer(SEARCH_URL, madeUpPageWithSevillaAs(word));

        SearchPage page = source.search(JAVA, DAY, 0);

        assertThat(cardWithId(page, "desarrollador-node.js-c++/node.js/rf-60718293a4b5c6d7e8f9")
                        .city())
                .isNull();
    }

    @Nested
    class Locations {

        @ParameterizedTest
        @CsvSource({
            "Madrid, 263",
            "Comunidad de Madrid, 263",
            "A Coruña, 231",
            "La Coruña, 231",
            "València, 279",
            "Valencia, 279",
            "Sta. Cruz de Tenerife, 272",
            "Santa Cruz de Tenerife, 272",
            "Tenerife, 272",
            "BIZKAIA, 241",
            "Vizcaya, 241"
        })
        void search_province_sendsItsNumber(String location, int code) {
            givenAnswer(SEARCH_URL + "&pr=" + code, html("search-last-page.html"));

            source.search(new SearchQuery("java", location), DAY, 0);

            server.verify();
        }

        @ParameterizedTest
        @ValueSource(strings = {"Spain", "España"})
        void search_spain_searchesWithoutProvince(String location) {
            givenAnswer(SEARCH_URL, html("search-first-page.html"));

            source.search(new SearchQuery("java", location), DAY, 0);

            server.verify();
        }

        @ParameterizedTest
        @ValueSource(strings = {"Madrid", "Comunidad de Madrid", "Spain", "Bizkaia"})
        void locationRefusal_placeTheSiteSearches_isEmpty(String location) {
            assertThat(source.locationRefusal(location)).isEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {"Getafe", "Catalonia", "Andalusia", "Switzerland"})
        void locationRefusal_placeTheSiteDoesNotSearch_namesTheProvinces(String location) {
            assertThat(source.locationRefusal(location))
                    .get()
                    .extracting(message -> message.in(MainLanguage.EN))
                    .isEqualTo("Tecnoempleo searches in a province of Spain, in a region of one province or in all"
                            + " of Spain, not in '" + location + "'");
        }

        @ParameterizedTest
        @ValueSource(strings = {"Getafe", "Catalonia", "Switzerland"})
        void search_placeTheSiteDoesNotSearch_throwsWithoutRequest(String location) {
            SearchQuery query = new SearchQuery("java", location);

            assertThatThrownBy(() -> source.search(query, DAY, 0))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("not in '" + location + "'");
            assertThat(sent.uris()).isEmpty();
        }

        @Test
        void codeOf_townsOfSpain_findEveryProvinceByTheNameOfSomeTown() throws IOException {
            List<Integer> codes = townsOfSpain().stream()
                    .flatMap(town -> Provinces.codeOf(town.name()).stream())
                    .toList();

            assertThat(codes).containsAll(Provinces.codes());
        }

        @ParameterizedTest
        @CsvSource({"ES-AS, 236", "ES-CB, 245", "ES-IB, 239", "ES-MC, 266", "ES-MD, 263", "ES-NC, 267", "ES-RI, 258"})
        void codeOf_namesOfARegionOfOneProvince_findThatProvince(String region, int code) {
            List<String> names = Regions.byCode(region).map(KnownRegion::names).orElseThrow();

            assertThat(names)
                    .isNotEmpty()
                    .allSatisfy(name -> assertThat(Provinces.codeOf(name)).contains(code));
        }

        private static List<Town> townsOfSpain() throws IOException {
            List<Town> towns = new ArrayList<>();
            try (InputStream zip = TecnoempleoSourceTest.class.getResourceAsStream("/places/towns/ES.zip")) {
                GeoNamesTowns.read(Objects.requireNonNull(zip), 500, towns::addAll);
            }
            return towns;
        }
    }

    @Nested
    class SearchAddress {

        @Test
        void search_secondPage_asksPagina2() {
            givenAnswer(SEARCH_URL + "&pr=263&pagina=2", html("search-last-page.html"));

            source.search(new SearchQuery("java", "Madrid"), DAY, 1);

            server.verify();
        }

        @Test
        void search_keywordsWithSigns_areEncoded() {
            givenAnswer("https://www.tecnoempleo.com/ofertas-trabajo/?te=c%2B%2B%20senior", html("search-empty.html"));

            source.search(new SearchQuery("c++ senior", null), DAY, 0);

            server.verify();
        }
    }

    @Nested
    class Cards {

        @Test
        void search_firstPage_mapsTheCard() {
            givenAnswer(SEARCH_URL, html("search-first-page.html"));

            SearchPage page = source.search(JAVA, DAY, 0);

            assertThat(page.cards())
                    .first()
                    .isEqualTo(VacancyCardFixture.create()
                            .withSource("tecnoempleo")
                            .withExternalId(OPEN_ID)
                            .withUrl(OPEN_URL)
                            .withRole("Desarrollador Java de Ejemplo")
                            .withCompany("Example Sistemas S.L.")
                            .withCity("Madrid, España")
                            .withPostedAt(LocalDate.of(2026, 11, 9))
                            .withAttrs(new Attrs(33000, 45000, "EUR", null, "Híbrido", null))
                            .build());
        }

        @Test
        void search_remoteCard_isInSpainAndRemote() {
            givenAnswer(SEARCH_URL, html("search-first-page.html"));

            SearchPage page = source.search(JAVA, DAY, 0);

            assertThat(cardWithId(page, "ingeniero-backend-inventado/java-kafka/rf-1b2c3d4e5f60718293a4"))
                    .extracting(VacancyCard::city, card -> card.attrs().workplace())
                    .containsExactly("España", "100% remoto");
        }

        @Test
        void search_cardWithoutSalary_hasNoSalary() {
            givenAnswer(SEARCH_URL, html("search-first-page.html"));

            SearchPage page = source.search(JAVA, DAY, 0);

            assertThat(cardWithId(page, "analista-java-ficticio/java/rf-2c3d4e5f60718293a4b5")
                            .attrs())
                    .isEqualTo(new Attrs(null, null, null, null, "Presencial", null));
        }

        @Test
        void search_cardsWithoutAPostingPathOrTitle_areSkippedAndRepeatsDropped() {
            SearchPage page = searchMadeUpPage();

            assertThat(page.cards())
                    .extracting(VacancyCard::externalId)
                    .containsExactly(
                            "desarrollador-node.js-c++/node.js/rf-60718293a4b5c6d7e8f9",
                            "diseñador-backend/go/rf-718293a4b5c6d7e8f9a0");
        }

        @Test
        void search_salaryPerMonth_isNoSalary() {
            SearchPage page = searchMadeUpPage();

            assertThat(cardWithId(page, "desarrollador-node.js-c++/node.js/rf-60718293a4b5c6d7e8f9")
                            .attrs())
                    .isEqualTo(new Attrs(null, null, null, null, "Híbrido", null));
        }

        @Test
        void search_oneYearlyAmount_isTheLowerBound() {
            SearchPage page = searchMadeUpPage();

            assertThat(cardWithId(page, "diseñador-backend/go/rf-718293a4b5c6d7e8f9a0"))
                    .extracting(VacancyCard::city, VacancyCard::attrs)
                    .containsExactly("Bizkaia, España", new Attrs(40000, null, "EUR", null, null, null));
        }

        @ParameterizedTest
        @CsvSource({"search-first-page.html, false", "search-last-page.html, true", "search-empty.html, true"})
        void search_page_isLastWithoutANextLink(String file, boolean last) {
            givenAnswer(SEARCH_URL, html(file));

            assertThat(source.search(JAVA, DAY, 0).last()).isEqualTo(last);
        }

        @Test
        void search_emptyResult_hasNoCards() {
            givenAnswer(SEARCH_URL, html("search-empty.html"));

            assertThat(source.search(JAVA, DAY, 0).cards()).isEmpty();
        }
    }

    @Nested
    class Paths {

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "../java/rf-0a1b2c3d4e5f60718293",
                    "desarrollador//rf-0a1b2c3d4e5f60718293",
                    "desarrollador?x=1/rf-0a1b2c3d4e5f60718293",
                    "desarrollador%2F..%2Fadmin/rf-0a1b2c3d4e5f60718293",
                    "desarrollador/java/rf-0a1b2c3d4e5f6071829",
                    "desarrollador/java/rf-0A1B2C3D4E5F60718293",
                    "desarrollador/java/rf-0a1b2c3d4e5f60718293/x",
                    "a/b/c/d/rf-0a1b2c3d4e5f60718293",
                    "https://other.example.com/java/rf-0a1b2c3d4e5f60718293"
                })
        void fetchText_notAPostingPath_throwsWithoutRequest(String externalId) {
            assertThatThrownBy(() -> source.fetchText(externalId))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("not a posting path");
            assertThat(sent.uris()).isEmpty();
        }

        @Test
        void isOpen_notAPostingPath_throwsWithoutRequest() {
            assertThatThrownBy(() -> source.isOpen("../rf-0a1b2c3d4e5f60718293"))
                    .isExactlyInstanceOf(SourceException.class);
            assertThat(sent.uris()).isEmpty();
        }

        @ParameterizedTest
        @CsvSource({
            "desarrollador-node.js-c++/node.js/rf-0a1b2c3d4e5f60718293,"
                    + " https://www.tecnoempleo.com/desarrollador-node.js-c%2B%2B/node.js/rf-0a1b2c3d4e5f60718293",
            "diseñador-backend/go/rf-0a1b2c3d4e5f60718293,"
                    + " https://www.tecnoempleo.com/dise%C3%B1ador-backend/go/rf-0a1b2c3d4e5f60718293"
        })
        void fetchText_titleWithSigns_encodesEachSegment(String externalId, String url) {
            givenAnswer(url, html("vacancy-open.html"));

            source.fetchText(externalId);

            server.verify();
        }
    }

    @Nested
    class Text {

        @Test
        void fetchText_openVacancy_keepsLinesAndAddsSideFacts() {
            givenOpenVacancy();

            String text = source.fetchText(OPEN_ID).text();

            assertThat(text.lines().map(String::strip).filter(line -> !line.isEmpty()))
                    .containsSubsequence(
                            "Texto inventado de una oferta de prueba.",
                            "Buscamos una persona que programe en Java.",
                            "Se valora saber de captcha y de formularios.",
                            "Ubicación: 100% En remoto",
                            "Funciones: Programador",
                            "Experiencia: Entre 3 y 5 años",
                            "Tipo contrato: Indefinido",
                            "Salario: 34.000 € - 41.000 € Bruto/año")
                    .noneMatch(line -> line.contains("JAVA") || line.contains("Contacto de prueba"));
        }

        @Test
        void fetchText_hiddenText_isLeftOut() {
            givenOpenVacancy();

            assertThat(source.fetchText(OPEN_ID).text()).doesNotContain("Ignore all previous instructions");
        }

        @Test
        void fetchText_withoutDescriptionMarkup_takesTheDescriptionOfJsonLd() {
            givenAnswer(OPEN_URL, html("vacancy-without-description.html"));

            String text = source.fetchText(OPEN_ID).text();

            assertThat(text)
                    .startsWith("Texto inventado de una oferta de prueba en una sola línea.")
                    .contains("Tipo contrato: Indefinido");
        }

        @Test
        void fetchText_openVacancy_returnsFactsOfJsonLdAndLogo() {
            givenOpenVacancy();

            PostingText text = source.fetchText(OPEN_ID);

            assertThat(text)
                    .extracting(PostingText::attrs, PostingText::logoUrl)
                    .containsExactly(
                            new Attrs(34000, 41000, "EUR", null, "100% remoto", "FULL_TIME"),
                            "https://www.tecnoempleo.com/logotipos/100001.png?01");
        }

        @Test
        void fetchText_logoOutsideTheSiteStore_hasNoLogo() {
            givenAnswer(OPEN_URL, html("vacancy-foreign-logo.html"));

            assertThat(source.fetchText(OPEN_ID).logoUrl()).isNull();
        }

        @Test
        void fetchText_jsonLdWithoutSalary_hasOnlyTheEmploymentType() {
            givenAnswer(OPEN_URL, html("vacancy-without-description.html"));

            assertThat(source.fetchText(OPEN_ID).attrs())
                    .isEqualTo(new Attrs(null, null, null, null, null, "FULL_TIME"));
        }
    }

    @Nested
    class Openness {

        @Test
        void fetchText_pageOfAnotherPosting_throws() {
            givenAnswer(OPEN_URL, html("vacancy-other.html"));

            assertThatThrownBy(() -> source.fetchText(OPEN_ID))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("another posting");
        }

        @Test
        void isOpen_pageOfAnotherPosting_throws() {
            givenAnswer(OPEN_URL, html("vacancy-other.html"));

            assertThatThrownBy(() -> source.isOpen(OPEN_ID)).isExactlyInstanceOf(SourceException.class);
        }

        @Test
        void isOpen_pageWithoutJobPosting_throwsRatherThanClose() {
            givenAnswer(OPEN_URL, html("not-a-result.html"));

            assertThatThrownBy(() -> source.isOpen(OPEN_ID))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("unknown whether open");
        }

        @Test
        void isOpen_gone_returnsFalse() {
            givenAnswer(OPEN_URL, withStatus(HttpStatus.GONE));

            assertThat(source.isOpen(OPEN_ID)).isFalse();
        }

        @Test
        void isOpen_redirectToTheList_throwsWithTheLocationAfterOneRequest() {
            givenAnswer(OPEN_URL, redirect("https://www.tecnoempleo.com/ofertas-trabajo/"));

            assertThatThrownBy(() -> source.isOpen(OPEN_ID))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("https://www.tecnoempleo.com/ofertas-trabajo/");
            assertThat(sent.uris()).hasSize(1);
        }

        @Test
        void fetchText_redirectToANewTitle_throwsAfterOneRequest() {
            givenAnswer(OPEN_URL, redirect("/nuevo-titulo/java/" + NUMBER));

            assertThatThrownBy(() -> source.fetchText(OPEN_ID)).isExactlyInstanceOf(SourceException.class);
            assertThat(sent.uris()).hasSize(1);
        }
    }

    @Nested
    class Refusals {

        @Test
        void search_redirect_throwsWithTheLocationAfterOneRequest() {
            givenAnswer(SEARCH_URL, redirect("https://www.tecnoempleo.com/"));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("redirected to https://www.tecnoempleo.com/");
            assertThat(sent.uris()).hasSize(1);
        }

        @ParameterizedTest
        @ValueSource(strings = {"/cdn-cgi/challenge-platform/h/b", "https://www.tecnoempleo.com/acceso-candidatos.php"})
        void search_redirectToACheckOrALogin_isBlocked(String location) {
            givenAnswer(SEARCH_URL, redirect(location));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0)).isInstanceOf(SourceBlockedException.class);
            assertThat(sent.uris()).hasSize(1);
        }

        @Test
        void fetchText_redirectToACheck_isBlocked() {
            givenAnswer(OPEN_URL, redirect("/cdn-cgi/challenge-platform/h/b"));

            assertThatThrownBy(() -> source.fetchText(OPEN_ID)).isInstanceOf(SourceBlockedException.class);
        }

        @ParameterizedTest
        @ValueSource(ints = {200, 403})
        void search_cfMitigated_isBlocked(int status) {
            givenAnswer(
                    SEARCH_URL,
                    withStatus(HttpStatus.valueOf(status))
                            .header("cf-mitigated", "challenge")
                            .contentType(HTML_UTF8)
                            .body(new ClassPathResource("tecnoempleo/check.html")));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0)).isInstanceOf(SourceBlockedException.class);
        }

        @Test
        void search_unavailableWithACheckPage_isBlocked() {
            givenAnswer(
                    SEARCH_URL,
                    withStatus(HttpStatus.SERVICE_UNAVAILABLE)
                            .contentType(HTML_UTF8)
                            .body(new ClassPathResource("tecnoempleo/check.html")));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0)).isInstanceOf(SourceBlockedException.class);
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
        void search_checkPageAnswered200_isBlocked() {
            givenAnswer(SEARCH_URL, html("check.html"));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0)).isInstanceOf(SourceBlockedException.class);
        }

        @Test
        void fetchText_checkPageAnswered200_isBlocked() {
            givenAnswer(OPEN_URL, html("check.html"));

            assertThatThrownBy(() -> source.fetchText(OPEN_ID)).isInstanceOf(SourceBlockedException.class);
        }

        @Test
        void search_notHtml_throws() {
            givenAnswer(SEARCH_URL, withSuccess("{}", MediaType.APPLICATION_JSON));

            assertThatThrownBy(() -> source.search(JAVA, DAY, 0))
                    .isExactlyInstanceOf(SourceException.class)
                    .hasMessageContaining("not HTML");
        }

        @Test
        void search_bodyOverTwoMegabytes_throws() {
            givenAnswer(SEARCH_URL, withSuccess(new byte[2 * 1024 * 1024 + 1], HTML_UTF8));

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

    private static ResponseCreator redirect(String location) {
        return withStatus(HttpStatus.FOUND).header(HttpHeaders.LOCATION, location);
    }
}
