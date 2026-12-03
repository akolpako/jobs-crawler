package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(UiRoutesController.class)
class UiRoutesControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @ParameterizedTest
    @ValueSource(strings = {"/vacancies", "/settings/runs", "/settings/title-rules/"})
    void get_uiRoute_forwardsToIndex(String path) {
        assertThat(mvc.get().uri(path)).hasStatusOk().hasForwardedUrl("/index.html");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/unknown", "/api", "/mcp"})
    void get_serverPath_returnsNotFound(String path) {
        assertThat(mvc.get().uri(path)).hasStatus(HttpStatus.NOT_FOUND).hasForwardedUrl(null);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/main-ABC123.js", "/favicon.ico"})
    void get_file_isNotForwarded(String path) {
        assertThat(mvc.get().uri(path)).hasForwardedUrl(null);
    }
}
