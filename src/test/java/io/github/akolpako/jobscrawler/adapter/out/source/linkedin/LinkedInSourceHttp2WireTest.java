package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.adapter.out.source.linkedin.Http2LoopbackServer.Request;
import io.github.akolpako.jobscrawler.adapter.out.source.linkedin.Http2LoopbackServer.StreamPriority;
import io.github.akolpako.jobscrawler.application.port.out.collect.AnswerLog;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.domain.config.SearchQuery;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.client.RestClient;

class LinkedInSourceHttp2WireTest extends LoopbackTransportTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-02T08:00:00Z"), ZoneOffset.UTC);
    private static final SearchQuery JAVA_IN_SWITZERLAND = new SearchQuery("java", "Switzerland");
    private static final Duration DAY = Duration.ofDays(1);
    private static final String POSTING_ID = "4000000101";
    private static final String POSTING_PATH = "/jobs-guest/jobs/api/jobPosting/4000000101";
    private static final String FIRST_PAGE_PATH = "/jobs-guest/jobs/api/seeMoreJobPostings/search"
            + "?keywords=java&location=Switzerland&f_TPR=r86400&f_JT=F&sortBy=DD&start=0";
    private static final String SECOND_PAGE_PATH = "/jobs-guest/jobs/api/seeMoreJobPostings/search"
            + "?keywords=java&location=Switzerland&f_TPR=r86400&f_JT=F&sortBy=DD&start=10";
    private static final String SEARCH_REFERER =
            "https://www.linkedin.com/jobs/search/?keywords=java&location=Switzerland";
    private static final String POSTING_REFERER = "https://www.linkedin.com/jobs/search/";

    @TempDir
    static Path keys;

    private static SelfSignedCertificate certificate;

    @BeforeAll
    static void makeCertificate() {
        certificate = SelfSignedCertificate.create(keys);
    }

    @Test
    void search_withoutCookies_sendsExactlyTheFieldsOfAChromeFetch() throws IOException {
        Http2LoopbackServer site = siteSetting(List.of());

        sourceOn(site).search(JAVA_IN_SWITZERLAND, DAY, 0);

        assertThat(site.requests())
                .extracting(Request::fields)
                .containsExactly(fetchFields(site, FIRST_PAGE_PATH, SEARCH_REFERER, List.of()));
    }

    @Test
    void fetchText_withoutCookies_sendsExactlyTheFieldsOfAChromeFetch() throws IOException {
        Http2LoopbackServer site = siteSetting(List.of());

        sourceOn(site).fetchText(POSTING_ID);

        assertThat(site.requests())
                .extracting(Request::fields)
                .containsExactly(fetchFields(site, POSTING_PATH, POSTING_REFERER, List.of()));
    }

    @ParameterizedTest
    @MethodSource("guestCookies")
    void search_withCookies_sendsEachInAFieldOfItsOwnBeforePriority(List<String> cookies) throws IOException {
        Http2LoopbackServer site = siteSetting(cookies);
        VacancySource run = sourceOn(site).session(AnswerLog.NONE);
        run.search(JAVA_IN_SWITZERLAND, DAY, 0);

        run.search(JAVA_IN_SWITZERLAND, DAY, 1);

        assertThat(site.requests())
                .last()
                .extracting(Request::fields)
                .isEqualTo(fetchFields(site, SECOND_PAGE_PATH, SEARCH_REFERER, cookies));
    }

    @ParameterizedTest
    @MethodSource("guestCookies")
    void fetchText_withCookies_sendsEachInAFieldOfItsOwnBeforePriority(List<String> cookies) throws IOException {
        Http2LoopbackServer site = siteSetting(cookies);
        VacancySource run = sourceOn(site).session(AnswerLog.NONE);
        run.search(JAVA_IN_SWITZERLAND, DAY, 0);

        run.fetchText(POSTING_ID);

        assertThat(site.requests())
                .last()
                .extracting(Request::fields)
                .isEqualTo(fetchFields(site, POSTING_PATH, POSTING_REFERER, cookies));
    }

    @Test
    void search_givesTheStreamTheWeightOfAChromeFetch() throws IOException {
        Http2LoopbackServer site = siteSetting(List.of());

        sourceOn(site).search(JAVA_IN_SWITZERLAND, DAY, 0);

        assertThat(site.requests()).extracting(Request::priority).containsExactly(new StreamPriority(0, true, 220));
    }

    private static Stream<List<String>> guestCookies() {
        return Stream.of(
                List.of("lidc=plain"),
                List.of("lang=v=2&lang=en-us", "bcookie=\"v=2&guest\"", "JSESSIONID=ajax:1", "aid=last"));
    }

    private static List<String> fetchFields(
            Http2LoopbackServer site, String path, String referer, List<String> cookies) {
        return Stream.of(
                        List.of(
                                ":method: GET",
                                ":authority: " + site.uri().getAuthority(),
                                ":scheme: https",
                                ":path: " + path,
                                "sec-ch-ua-platform: \"macOS\"",
                                "user-agent: Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 "
                                        + "(KHTML, like Gecko) Chrome/159.0.0.0 Safari/537.36",
                                "accept: text/html, */*; q=0.01",
                                "sec-ch-ua: \"Google Chrome\";v=\"159\", \"Not/A)Brand\";v=\"8\", "
                                        + "\"Chromium\";v=\"159\"",
                                "sec-ch-ua-mobile: ?0",
                                "sec-fetch-site: same-origin",
                                "sec-fetch-mode: cors",
                                "sec-fetch-dest: empty",
                                "referer: " + referer,
                                "accept-encoding: gzip, deflate, br, zstd",
                                "accept-language: en-US,en;q=0.9,de;q=0.8"),
                        cookies.stream().map(cookie -> "cookie: " + cookie).toList(),
                        List.of("priority: u=1, i"))
                .flatMap(List::stream)
                .toList();
    }

    private Http2LoopbackServer siteSetting(List<String> cookies) throws IOException {
        return opened(new Http2LoopbackServer(
                certificate.serverContext(),
                LinkedInSourceHttp2WireTest::savedPage,
                cookies.stream().map(cookie -> cookie + "; Path=/; Secure").toList()));
    }

    private static byte[] savedPage(String path) {
        String file = path.equals(POSTING_PATH) ? "job-posting-open.html" : "search-page.html";
        try {
            return new ClassPathResource("linkedin/" + file).getContentAsByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static LinkedInSource sourceOn(Http2LoopbackServer site) {
        return new LinkedInSource(
                RestClient.builder().requestInterceptor(new ToLoopback(site.uri())),
                HttpClientSettings.defaults(),
                new CurlImpersonateProperties(
                        CurlImpersonateBinary.path().toString(),
                        "chrome152_macos",
                        certificate.caBundle().toString()),
                CLOCK);
    }
}
