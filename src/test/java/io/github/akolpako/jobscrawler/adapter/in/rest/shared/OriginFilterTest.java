package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.adapter.in.rest.config.SourceController;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.ResetSourceLimitsUseCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(controllers = SourceController.class, properties = "jobs.web.allowed-origins=http://jobs.home.lan:8080")
class OriginFilterTest {

    private static final String SOURCE_JSON = """
            {"enabled": true, "keywords": [], "locations": [], "limits": {"pagesPerQuery": 30, "textsPerRun": 100, "pauseMs": 1000}}""";

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private ConfigureUseCase configure;

    @MockitoBean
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

    @Test
    void request_originWithoutHost_isForbidden() {
        assertThat(mvc.get().uri("/api/sources").header(HttpHeaders.ORIGIN, "http://localhost:8080"))
                .hasStatus(HttpStatus.FORBIDDEN);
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
