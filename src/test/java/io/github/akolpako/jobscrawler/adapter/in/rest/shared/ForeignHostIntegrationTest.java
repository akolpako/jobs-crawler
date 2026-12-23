package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RawHttp.RawResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

@SpringBootTest(
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {
            "jobs.web.allowed-origins=http://jobs.home.lan:8731,https://jobs.example.com",
            "spring.web.resources.static-locations=classpath:/ui-build/"
        })
@Import(EmbeddedMongoConfiguration.class)
class ForeignHostIntegrationTest {

    private static final String FOREIGN = "Host: rebind.example:8731";
    private static final String INITIALIZE = """
            {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18",\
            "capabilities":{},"clientInfo":{"name":"test","version":"1"}}}""";

    @LocalServerPort
    private int port;

    private RawHttp http;

    @BeforeEach
    void connect() {
        http = new RawHttp(port);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "/",
                "/index.html",
                "/main-ABCD1234.js",
                "/vacancies",
                "/api/sources",
                "/api/export?scope=full",
                "/api/no-such-path",
                "/mcp",
                "/actuator/health"
            })
    void get_foreignHost_isForbiddenWithoutNamingIt(String path) {
        RawResponse response = http.get(path, FOREIGN);

        assertThat(response.status()).isEqualTo(403);
        assertThat(response.head()).contains("Content-Type: application/problem+json");
        assertThat(response.body())
                .contains("http://localhost:8731", "JOBS_WEB_ALLOWED_ORIGINS")
                .doesNotContain("rebind");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "http://rebind.example:8731",
                "http://localhost:8731",
                "http://jobs.home.lan:8731",
                "https://jobs.example.com"
            })
    void get_foreignHostWithAnyOrigin_isForbidden(String origin) {
        assertThat(http.get("/api/sources", FOREIGN, "Origin: " + origin).status())
                .isEqualTo(403);
    }

    @ParameterizedTest
    @CsvSource({"/mcp, http://localhost:8731", "/mcp,", "/api/sources, http://localhost:8731", "/api/sources,"})
    void post_foreignHost_isForbidden(String path, String origin) {
        String originLine = origin == null ? "Accept-Language: en" : "Origin: " + origin;

        assertThat(http.postJson(path, INITIALIZE, FOREIGN, originLine).status())
                .isEqualTo(403);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"X-Forwarded-Host: localhost", "X-Forwarded-Host: jobs.home.lan", "Forwarded: host=localhost"})
    void get_foreignHostForwardedAsOwn_isForbidden(String header) {
        assertThat(http.get("/api/sources", FOREIGN, header).status()).isEqualTo(403);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "Host: localhost.example",
                "Host: 127.0.0.1.example",
                "Host: jobs.home.lan.example",
                "Host: localhost.",
                "Host:",
                "Host: "
            })
    void get_lookalikeOrEmptyHost_isForbidden(String host) {
        assertThat(http.get("/api/sources", host).status()).isEqualTo(403);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "Host: localhost, rebind.example",
                "Host: rebind.example@localhost",
                "Host: localhost/rebind",
                "Host: localhost:port",
                "Host: [::1",
                "Host: localhost\r\nHost: rebind.example",
                "Host: localhost\r\nHost: localhost",
                "Accept-Language: en"
            })
    void get_malformedRepeatedOrMissingHost_isRefusedByTheServer(String headers) {
        assertThat(http.get("/api/sources", headers).status()).isEqualTo(400);
    }

    @Test
    void get_oldProtocolWithoutHost_isForbidden() {
        assertThat(http.send("GET /api/sources HTTP/1.0").status()).isEqualTo(403);
    }

    @Test
    void get_foreignHostInTheRequestLine_isRefused() {
        assertThat(http.send("GET http://rebind.example/api/sources HTTP/1.1", "Host: localhost")
                        .status())
                .isEqualTo(400);
        assertThat(http.send("GET http://rebind.example/api/sources HTTP/1.0").status())
                .isEqualTo(403);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "localhost",
                "LOCALHOST:18731",
                "127.0.0.1",
                "127.0.0.1:18731",
                "[::1]",
                "[::1]:18731",
                "jobs.home.lan:8731",
                "jobs.home.lan",
                "jobs.example.com",
                "jobs.example.com:443"
            })
    void get_ownHostWithoutOrigin_isAnswered(String host) {
        assertThat(http.get("/", "Host: " + host).status()).isEqualTo(200);
        assertThat(http.get("/api/sources", "Host: " + host).status()).isEqualTo(200);
        assertThat(http.get("/actuator/health", "Host: " + host).status()).isEqualTo(200);
    }

    @ParameterizedTest
    @CsvSource({
        "http://jobs.home.lan:8731, jobs.home.lan:8731",
        "https://jobs.example.com, jobs.example.com",
        "https://jobs.example.com, localhost:8731"
    })
    void get_listedOrigin_isAnswered(String origin, String host) {
        assertThat(http.get("/api/sources", "Host: " + host, "Origin: " + origin)
                        .status())
                .isEqualTo(200);
    }

    @ParameterizedTest
    @ValueSource(strings = {"localhost:8731", "127.0.0.1:8731", "[::1]:8731", "jobs.home.lan:8731"})
    void mcp_ownHostWithoutOrigin_isAnswered(String host) {
        RawResponse response = http.postJson("/mcp", INITIALIZE, "Host: " + host);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.body()).contains("\"serverInfo\"");
    }

    @ParameterizedTest
    @CsvSource({
        "/, localhost, 200",
        "/main-ABCD1234.js, localhost, 200",
        "/vacancies, localhost, 200",
        "/api/sources, localhost, 200",
        "/api/export?scope=full, localhost, 200",
        "/actuator/health, localhost, 200",
        "/api/no-such-path, localhost, 404",
        "/api/vacancies/none, localhost, 404",
        "/api/sources, rebind.example, 403"
    })
    void get_anyAnswer_forbidsFramesAndSniffing(String path, String host, int status) {
        RawResponse response = http.get(path, "Host: " + host);

        assertThat(response.status()).isEqualTo(status);
        assertThat(response.head())
                .containsOnlyOnce("Content-Security-Policy: frame-ancestors 'none'")
                .containsOnlyOnce("X-Frame-Options: DENY")
                .containsOnlyOnce("X-Content-Type-Options: nosniff");
    }
}
