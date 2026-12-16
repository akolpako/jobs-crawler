package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.akolpako.jobscrawler.application.port.out.collect.AnswerLog;
import io.github.akolpako.jobscrawler.application.port.out.collect.SearchPage;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.domain.config.SearchQuery;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.GZIPOutputStream;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.support.HttpRequestWrapper;
import org.springframework.web.client.RestClient;

class LinkedInSourceWireTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-02T08:00:00Z"), ZoneOffset.UTC);
    private static final SearchQuery JAVA_IN_SWITZERLAND = new SearchQuery("java", "Switzerland");
    private static final Duration DAY = Duration.ofDays(1);
    private static final String POSTING_ID = "4000000101";
    private static final CurlImpersonateProperties REAL_BINARY =
            new CurlImpersonateProperties(CurlImpersonateBinary.path().toString(), "chrome152_macos", null);
    private static final String GUEST_COOKIES = "bcookie=\"v=2&guest\"; lidc=\"b=VGST07:s=V\"";

    private final SavedSite site = new SavedSite();
    private LinkedInSource source;

    @BeforeEach
    void start() throws IOException {
        site.start();
        RestClient.Builder builder = RestClient.builder().requestInterceptor(this::toSavedSite);
        source = new LinkedInSource(builder, HttpClientSettings.defaults(), REAL_BINARY, CLOCK);
    }

    @AfterEach
    void stop() {
        site.stop();
    }

    @Test
    void search_plainHttp_speaksHttp11WithoutAskingForAnUpgrade() {
        site.answersSearchPage();

        source.search(JAVA_IN_SWITZERLAND, DAY, 0);

        assertThat(site.received())
                .singleElement()
                .satisfies(request -> assertThat(request.protocol()).isEqualTo("HTTP/1.1"))
                .satisfies(request -> assertThat(request.headers()).doesNotContainKeys("Upgrade", "Http2-settings"));
    }

    @Test
    void search_sendsTheHeadersOfOneChromeFromItsSearchPage() {
        site.answersSearchPage();

        source.search(JAVA_IN_SWITZERLAND, DAY, 0);

        assertThat(site.received())
                .singleElement()
                .extracting(Received::headers, InstanceOfAssertFactories.map(String.class, String.class))
                .containsEntry("User-agent", ChromeHeaders.USER_AGENT)
                .containsEntry("Accept", "text/html, */*; q=0.01")
                .containsEntry("Accept-language", ChromeHeaders.ACCEPT_LANGUAGE)
                .containsEntry("Accept-encoding", "gzip, deflate, br, zstd")
                .containsEntry("Sec-ch-ua", ChromeHeaders.SEC_CH_UA)
                .containsEntry("Sec-ch-ua-mobile", "?0")
                .containsEntry("Sec-ch-ua-platform", "\"macOS\"")
                .containsEntry("Sec-fetch-dest", "empty")
                .containsEntry("Sec-fetch-mode", "cors")
                .containsEntry("Sec-fetch-site", "same-origin")
                .containsEntry("Referer", "https://www.linkedin.com/jobs/search/?keywords=java&location=Switzerland")
                .doesNotContainKeys("Cookie", "Upgrade-insecure-requests", "Sec-fetch-user", "Content-length");
    }

    @Test
    void fetchText_sendsTheHeadersOfAFetchFromTheSearchPage() {
        site.answersPosting();

        source.fetchText(POSTING_ID);

        assertThat(site.received())
                .singleElement()
                .extracting(Received::headers, InstanceOfAssertFactories.map(String.class, String.class))
                .containsEntry("User-agent", ChromeHeaders.USER_AGENT)
                .containsEntry("Accept", "text/html, */*; q=0.01")
                .containsEntry("Sec-fetch-dest", "empty")
                .containsEntry("Sec-fetch-mode", "cors")
                .containsEntry("Sec-fetch-site", "same-origin")
                .containsEntry("Referer", "https://www.linkedin.com/jobs/search/")
                .doesNotContainKeys("Upgrade-insecure-requests", "Sec-fetch-user");
    }

    @Test
    void search_gzippedPage_readsItsCards() {
        site.answersSearchPage();

        SearchPage page = source.search(JAVA_IN_SWITZERLAND, DAY, 0);

        assertThat(page.cards()).hasSize(10);
    }

    @Test
    void session_nextRequest_sendsBackTheCookiesTheSiteSet() {
        site.answersSearchPage();
        site.answersSearchPage();
        VacancySource run = source.session(AnswerLog.NONE);

        run.search(JAVA_IN_SWITZERLAND, DAY, 0);
        run.search(JAVA_IN_SWITZERLAND, DAY, 1);

        assertThat(site.received())
                .extracting(request -> request.headers().get("Cookie"))
                .containsExactly(null, GUEST_COOKIES);
    }

    @Test
    void session_newRun_startsWithoutCookies() {
        site.answersSearchPage();
        site.answersSearchPage();
        source.session(AnswerLog.NONE).search(JAVA_IN_SWITZERLAND, DAY, 0);

        source.session(AnswerLog.NONE).search(JAVA_IN_SWITZERLAND, DAY, 0);

        assertThat(site.received())
                .extracting(request -> request.headers().get("Cookie"))
                .containsExactly(null, null);
    }

    @Test
    void search_tooManyRequests_namesTheHeadersOfTheRefusal() {
        site.answersTooManyRequests();

        assertThatThrownBy(() -> source.search(JAVA_IN_SWITZERLAND, DAY, 0))
                .asInstanceOf(InstanceOfAssertFactories.type(SourceBlockedException.class))
                .extracting(SourceBlockedException::headers, InstanceOfAssertFactories.list(String.class))
                .contains("X-li-fabric", "X-li-uuid", "Set-cookie")
                .doesNotContain("prod-lva1");
    }

    private ClientHttpResponse toSavedSite(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        URI local = site.address(request.getURI());
        return execution.execute(new LocalRequest(request, local), body);
    }

    private static final class LocalRequest extends HttpRequestWrapper {

        private final URI uri;

        LocalRequest(HttpRequest request, URI uri) {
            super(request);
            this.uri = uri;
        }

        @Override
        public URI getURI() {
            return uri;
        }
    }

    private record Received(String protocol, Map<String, String> headers) {

        static Received of(HttpExchange exchange) {
            Headers headers = exchange.getRequestHeaders();
            Map<String, String> first = new TreeMap<>();
            headers.forEach((name, values) -> first.put(name, values.getFirst()));
            return new Received(exchange.getProtocol(), first);
        }
    }

    private static final class SavedSite {

        private final Deque<Answer> answers = new ArrayDeque<>();
        private final List<Received> received = new ArrayList<>();
        private HttpServer http;

        void start() throws IOException {
            http = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            http.createContext("/", this::answer);
            http.start();
        }

        void stop() {
            http.stop(0);
        }

        URI address(URI original) {
            return URI.create("http://" + InetAddress.getLoopbackAddress().getHostAddress() + ":"
                    + http.getAddress().getPort() + original.getRawPath()
                    + (original.getRawQuery() == null ? "" : "?" + original.getRawQuery()));
        }

        void answersSearchPage() {
            answers.add(new Answer(
                    200,
                    gzip(saved("search-page.html")),
                    Map.of(
                            "Content-Type", "text/html; charset=utf-8",
                            "Content-Encoding", "gzip")));
        }

        void answersPosting() {
            answers.add(new Answer(200, saved("job-posting-open.html"), Map.of("Content-Type", "text/html")));
        }

        void answersTooManyRequests() {
            answers.add(new Answer(
                    429,
                    saved("blocked-429.html"),
                    Map.of(
                            "Content-Type", "text/html",
                            "X-Li-Fabric", "prod-lva1",
                            "X-Li-Uuid", "AAX",
                            "Set-Cookie", "lidc=\"b=VGST07\"; Path=/")));
        }

        List<Received> received() {
            return List.copyOf(received);
        }

        private void answer(HttpExchange exchange) throws IOException {
            received.add(Received.of(exchange));
            Answer next = answers.remove();
            next.headers().forEach(exchange.getResponseHeaders()::add);
            exchange.getResponseHeaders().add("Set-Cookie", "bcookie=\"v=2&guest\"; Path=/; Max-Age=31536000");
            exchange.getResponseHeaders().add("Set-Cookie", "lidc=\"b=VGST07:s=V\"; Path=/");
            exchange.sendResponseHeaders(next.status(), next.body().length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(next.body());
            }
        }

        private static byte[] saved(String fixture) {
            try {
                return new ClassPathResource("linkedin/" + fixture).getContentAsByteArray();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        private static byte[] gzip(byte[] body) {
            ByteArrayOutputStream zipped = new ByteArrayOutputStream();
            try (GZIPOutputStream out = new GZIPOutputStream(zipped)) {
                out.write(body);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return zipped.toByteArray();
        }
    }

    private record Answer(int status, byte[] body, Map<String, String> headers) {}
}
