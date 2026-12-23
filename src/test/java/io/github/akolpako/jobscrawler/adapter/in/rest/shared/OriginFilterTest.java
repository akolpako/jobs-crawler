package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.ResetSourceLimitsUseCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@RestSliceTest
class OriginFilterTest {

    private static final String SOURCE_JSON = """
            {"enabled": true, "keywords": [], "locations": [], "limits": {"pagesPerQuery": 30, "textsPerRun": 100, "pauseMs": 1000}}""";

    private static final String FOREIGN_HOST = "The program does not answer under this address. Open it as localhost, "
            + "for example http://localhost:8731, or list the address in the setting JOBS_WEB_ALLOWED_ORIGINS, "
            + "for example JOBS_WEB_ALLOWED_ORIGINS=http://jobs.home.lan:8731, and start the program again. With "
            + "Docker the setting is a line in the file .env next to docker-compose.yml, and docker compose up -d "
            + "applies it.";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private ConfigureUseCase configure;

    @Autowired
    private ResetSourceLimitsUseCase limits;

    @Test
    void request_noOrigin_passes() {
        assertThat(mvc.get().uri("/api/sources").header(HttpHeaders.HOST, "localhost:8080"))
                .hasStatusOk();
    }

    @ParameterizedTest
    @CsvSource({
        "http://localhost:8080, localhost:8080",
        "http://127.0.0.1:8080, 127.0.0.1:8080",
        "http://[::1]:8080, [::1]:8080",
        "http://localhost:4200, localhost:4200",
        "http://LOCALHOST:8080, localhost:8080"
    })
    void request_ownLoopbackOrigin_passes(String origin, String host) {
        assertThat(mvc.get()
                        .uri("/api/sources")
                        .header(HttpHeaders.ORIGIN, origin)
                        .header(HttpHeaders.HOST, host))
                .hasStatusOk();
    }

    @Test
    void request_configuredOrigin_passes() {
        assertThat(mvc.get()
                        .uri("/api/sources")
                        .header(HttpHeaders.ORIGIN, "http://jobs.home.lan:8080")
                        .header(HttpHeaders.HOST, "jobs.home.lan:8080"))
                .hasStatusOk();
    }

    @ParameterizedTest
    @CsvSource({
        "https://evil.example, localhost:8080",
        "http://localhost:3000, localhost:8080",
        "http://evil.example:8080, evil.example:8080",
        "null, localhost:8080",
        "file://, localhost:8080",
        "http://localhost:8080.evil.example, localhost:8080.evil.example"
    })
    void request_foreignOrigin_isForbidden(String origin, String host) {
        assertThat(mvc.get()
                        .uri("/api/sources")
                        .header(HttpHeaders.ORIGIN, origin)
                        .header(HttpHeaders.HOST, host))
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"status": 403, "title": "Forbidden"}""");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "localhost",
                "LocalHost:9000",
                "127.0.0.1",
                "127.0.0.1:18731",
                "[::1]",
                "[::1]:18731",
                "jobs.home.lan:8080",
                "jobs.home.lan",
                "JOBS.home.lan:443"
            })
    void request_ownHostWithoutOrigin_passes(String host) {
        assertThat(mvc.get().uri("/api/sources").header(HttpHeaders.HOST, host)).hasStatusOk();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "evil.example",
                "evil.example:8080",
                "localhost.example",
                "127.0.0.1.example:8080",
                "jobs.home.lan.example",
                "evil.example@localhost",
                "localhost@example.com",
                "localhost, evil.example",
                "localhost:8080:8080",
                "localhost:",
                "localhost:port",
                "localhost.",
                "localhost/",
                "http://localhost",
                " ",
                "",
                "[::1",
                "::1",
                "127.1",
                "2130706433",
                "0.0.0.0"
            })
    void request_foreignOrMalformedHost_isForbidden(String host) {
        ProblemAssert.assertThat(mvc.get().uri("/api/sources").header(HttpHeaders.HOST, host))
                .isProblem(HttpStatus.FORBIDDEN, FOREIGN_HOST);
    }

    @Test
    void request_twoHosts_isForbidden() {
        ProblemAssert.assertThat(mvc.get().uri("/api/sources").header(HttpHeaders.HOST, "localhost", "evil.example"))
                .isProblem(HttpStatus.FORBIDDEN, FOREIGN_HOST);
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://jobs.home.lan:8080", "http://localhost:8080", "http://evil.example"})
    void request_foreignHostWithAnyOrigin_isForbidden(String origin) {
        ProblemAssert.assertThat(mvc.get()
                        .uri("/api/sources")
                        .header(HttpHeaders.ORIGIN, origin)
                        .header(HttpHeaders.HOST, "evil.example"))
                .isProblem(HttpStatus.FORBIDDEN, FOREIGN_HOST);
    }

    @ParameterizedTest
    @CsvSource({"X-Forwarded-Host, localhost", "X-Forwarded-Host, jobs.home.lan", "Forwarded, host=localhost"})
    void request_foreignHostWithForwardedOwnOne_isForbidden(String header, String value) {
        ProblemAssert.assertThat(mvc.get()
                        .uri("/api/sources")
                        .header(HttpHeaders.HOST, "evil.example")
                        .header(header, value))
                .isProblem(HttpStatus.FORBIDDEN, FOREIGN_HOST);
    }

    @Test
    void put_foreignOrigin_changesNothing() {
        mvc.put()
                .uri("/api/sources/jobsch")
                .contentType(MediaType.APPLICATION_JSON)
                .content(SOURCE_JSON)
                .header(HttpHeaders.ORIGIN, "https://evil.example")
                .header(HttpHeaders.HOST, "localhost:8080")
                .exchange();

        verify(configure, never()).saveSource(any());
    }
}
