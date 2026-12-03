package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(
        controllers = UiRoutesController.class,
        properties = "spring.web.resources.static-locations=classpath:/ui-build/")
class UiFilesTest {

    @Autowired
    private MockMvcTester mvc;

    @ParameterizedTest
    @ValueSource(strings = {"/index.html", "/main-ABCD1234.js"})
    void get_fileOfTheBuild_isCheckedAgainEveryTime(String path) {
        assertThat(mvc.get().uri(path))
                .hasStatusOk()
                .hasHeader(HttpHeaders.CACHE_CONTROL, "no-cache")
                .doesNotContainHeader(HttpHeaders.LAST_MODIFIED);
    }
}
