package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.zip.GZIPOutputStream;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

class CurlImpersonateRequestFactoryTest extends LoopbackTransportTest {

    private static final HttpClientSettings ONE_SECOND_EACH =
            HttpClientSettings.defaults().withTimeouts(Duration.ofSeconds(1), Duration.ofSeconds(1));
    private static final CurlImpersonateProperties REAL_BINARY =
            new CurlImpersonateProperties(CurlImpersonateBinary.path().toString(), "chrome152_macos", null);
    private static final CurlImpersonateProperties MISSING_BINARY =
            new CurlImpersonateProperties("/nonexistent/curl-impersonate", "chrome152_macos", null);
    private static final String OK_TEXT =
            "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 5\r\nConnection: close\r\n\r\nhello";

    private final CurlImpersonateRequestFactory factory =
            new CurlImpersonateRequestFactory(REAL_BINARY, ONE_SECOND_EACH);

    @Test
    void execute_sendsExactlyTheGivenHeadersPlusHostOverHttp11() throws IOException {
        RawLoopbackServer site = opened(RawLoopbackServer.http(OK_TEXT));
        ClientHttpRequest request = factory.createRequest(site.uri("http", "/jobs?q=java"), HttpMethod.GET);
        request.getHeaders().add("User-Agent", "Chrome/159");
        request.getHeaders().add("Accept", "*/*");
        request.getHeaders().add("Accept-Encoding", "gzip, deflate, br, zstd");
        request.getHeaders().add("Referer", "https://www.linkedin.com/jobs/search");
        request.getHeaders().add("Cookie", "lidc=\"b=VGST07\"");

        request.execute();

        assertThat(site.heads())
                .singleElement()
                .extracting(head -> List.of(head.split("\n")))
                .asInstanceOf(InstanceOfAssertFactories.list(String.class))
                .containsExactlyInAnyOrder(
                        "GET /jobs?q=java HTTP/1.1",
                        "Host: 127.0.0.1:" + site.port(),
                        "User-Agent: Chrome/159",
                        "Accept: */*",
                        "Accept-Encoding: gzip, deflate, br, zstd",
                        "Referer: https://www.linkedin.com/jobs/search",
                        "Cookie: lidc=\"b=VGST07\"");
    }

    @Test
    void execute_redirect_returnsLocationAndEveryCookieWithoutFollowing() throws IOException {
        RawLoopbackServer site = opened(RawLoopbackServer.http(
                "HTTP/1.1 302 Found\r\n" + "Location: /authwall\r\nSet-Cookie: bcookie=1\r\nSet-Cookie: lidc=2\r\n"
                        + "Content-Length: 0\r\nConnection: close\r\n\r\n"));

        ClientHttpResponse response =
                factory.createRequest(site.uri("http", "/"), HttpMethod.GET).execute();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatusCode.valueOf(302));
        assertThat(response.getHeaders().getLocation()).isEqualTo(URI.create("/authwall"));
        assertThat(response.getHeaders().get("Set-Cookie")).containsExactly("bcookie=1", "lidc=2");
        assertThat(site.heads()).hasSize(1);
    }

    @ParameterizedTest
    @CsvSource({"999, Request denied", "429, Too Many Requests"})
    void execute_blockedStatus_isParsed(int status, String text) throws IOException {
        RawLoopbackServer site = opened(RawLoopbackServer.http(
                "HTTP/1.1 " + status + " " + text + "\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"));

        ClientHttpResponse response =
                factory.createRequest(site.uri("http", "/"), HttpMethod.GET).execute();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatusCode.valueOf(status));
        assertThat(response.getStatusText()).isEqualTo(text);
    }

    @Test
    void execute_earlyHints_takesTheFinalAnswer() throws IOException {
        RawLoopbackServer site =
                opened(RawLoopbackServer.http("HTTP/1.1 103 Early Hints\r\nLink: </a.css>\r\n\r\n" + OK_TEXT));

        ClientHttpResponse response =
                factory.createRequest(site.uri("http", "/"), HttpMethod.GET).execute();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatusCode.valueOf(200));
        assertThat(response.getHeaders().containsHeader("Link")).isFalse();
        assertThat(response.getBody()).hasContent("hello");
    }

    @Test
    void execute_gzipBody_isUnpacked() throws IOException {
        RawLoopbackServer site =
                opened(RawLoopbackServer.http(answer("Content-Encoding: gzip", gzip("<li>card</li>"))));

        ClientHttpResponse response =
                factory.createRequest(site.uri("http", "/"), HttpMethod.GET).execute();

        assertThat(response.getBody()).hasContent("<li>card</li>");
    }

    @Test
    void retrieve_gzipBody_isReadOnceWithoutTheHeadersOfThePackedBytes() throws IOException {
        RawLoopbackServer site =
                opened(RawLoopbackServer.http(answer("Content-Encoding: gzip", gzip("<li>card</li>"))));
        RestClient client = RestClient.builder().requestFactory(factory).build();

        ResponseEntity<String> page =
                client.get().uri(site.uri("http", "/")).retrieve().toEntity(String.class);

        assertThat(page.getBody()).isEqualTo("<li>card</li>");
        assertThat(page.getHeaders().headerNames()).doesNotContain("Content-Encoding", "Content-Length");
    }

    @Test
    void execute_bodyOverOneMegabyte_isCut() throws IOException {
        RawLoopbackServer site =
                opened(RawLoopbackServer.http(answer("Content-Type: text/plain", new byte[1_500_000])));

        ClientHttpResponse response =
                factory.createRequest(site.uri("http", "/"), HttpMethod.GET).execute();

        assertThat(response.getBody().readAllBytes()).hasSize(1024 * 1024);
    }

    @Test
    void retrieve_siteSilentPastMaxTime_failsAsUnreachable() throws IOException {
        ServerSocket silent = opened(new ServerSocket(0, 50, InetAddress.getLoopbackAddress()));
        RestClient client = RestClient.builder().requestFactory(factory).build();

        assertThatThrownBy(() -> client.get()
                        .uri("http://127.0.0.1:" + silent.getLocalPort() + "/")
                        .retrieve()
                        .toBodilessEntity())
                .isInstanceOf(ResourceAccessException.class)
                .hasMessageContaining("exited with 28");
    }

    @Test
    void retrieve_closedPort_failsAsUnreachable() {
        RestClient client = RestClient.builder().requestFactory(factory).build();

        assertThatThrownBy(() -> client.get()
                        .uri("http://127.0.0.1:" + closedPort() + "/")
                        .retrieve()
                        .toBodilessEntity())
                .isInstanceOf(ResourceAccessException.class)
                .hasMessageContaining("exited with 7");
    }

    @Test
    void retrieve_missingBinary_namesItsPath() {
        RestClient client = RestClient.builder()
                .requestFactory(new CurlImpersonateRequestFactory(MISSING_BINARY, ONE_SECOND_EACH))
                .build();

        assertThatThrownBy(() -> client.get()
                        .uri("http://127.0.0.1:" + closedPort() + "/")
                        .retrieve()
                        .toBodilessEntity())
                .isInstanceOf(ResourceAccessException.class)
                .hasMessageContaining("/nonexistent/curl-impersonate");
    }

    @Test
    void createRequest_post_isRefused() {
        assertThatThrownBy(() -> factory.createRequest(URI.create("http://127.0.0.1/"), HttpMethod.POST))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Nested
    class RefusedBeforeTheProcessStarts {

        private final CurlImpersonateRequestFactory missingBinary =
                new CurlImpersonateRequestFactory(MISSING_BINARY, ONE_SECOND_EACH);

        @ParameterizedTest
        @ValueSource(strings = {"lidc=1\r\nX-Injected: 1", "lidc=1\nX-Injected: 1", "lidc=1\r"})
        void execute_valueWithLineBreak_isRefused(String value) throws IOException {
            ClientHttpRequest request = missingBinary.createRequest(URI.create("http://127.0.0.1/"), HttpMethod.GET);
            request.getHeaders().add("Cookie", value);

            assertThatThrownBy(request::execute)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("line break");
        }

        @ParameterizedTest
        @ValueSource(strings = {"@/etc/passwd", "-K", "X-Two: headers", "X-Name;", "X-One,X-Two", " "})
        void execute_nameCurlWouldReadAsFileOrOption_isRefused(String name) throws IOException {
            ClientHttpRequest request = missingBinary.createRequest(URI.create("http://127.0.0.1/"), HttpMethod.GET);
            request.getHeaders().add(name, "x");

            assertThatThrownBy(request::execute)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Header name not allowed");
        }

        @ParameterizedTest
        @ValueSource(strings = {"", " "})
        void execute_blankValueCurlWouldReadAsRemoval_isRefused(String value) throws IOException {
            ClientHttpRequest request = missingBinary.createRequest(URI.create("http://127.0.0.1/"), HttpMethod.GET);
            request.getHeaders().add("Cookie", value);

            assertThatThrownBy(request::execute)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("blank value");
        }
    }

    @Nested
    class Proxy_ {

        @Test
        void execute_httpProxy_receivesTheRequest() throws IOException {
            ConnectProxy proxy = opened(new ConnectProxy());
            ProxySelector.setDefault(new FixedProxySelector(new Proxy(Proxy.Type.HTTP, proxy.address())));

            ClientHttpResponse response = factory.createRequest(
                            URI.create("http://127.0.0.1:" + closedPort() + "/jobs"), HttpMethod.GET)
                    .execute();

            assertThat(response.getBody()).hasContent("proxied");
            assertThat(proxy.heads()).singleElement().asString().startsWith("GET http://127.0.0.1:");
        }

        @Test
        void execute_direct_goesStraightToTheSite() throws IOException {
            ConnectProxy proxy = opened(new ConnectProxy());
            RawLoopbackServer site = opened(RawLoopbackServer.http(OK_TEXT));
            ProxySelector.setDefault(new FixedProxySelector(Proxy.NO_PROXY));

            ClientHttpResponse response =
                    factory.createRequest(site.uri("http", "/"), HttpMethod.GET).execute();

            assertThat(response.getBody()).hasContent("hello");
            assertThat(proxy.heads()).isEmpty();
        }
    }

    private static int closedPort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return socket.getLocalPort();
        }
    }

    private static byte[] answer(String header, byte[] body) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(("HTTP/1.1 200 OK\r\n" + header + "\r\nContent-Length: " + body.length
                        + "\r\nConnection: close\r\n\r\n")
                .getBytes(StandardCharsets.ISO_8859_1));
        out.writeBytes(body);
        return out.toByteArray();
    }

    private static byte[] gzip(String text) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
            gzip.write(text.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }
}
