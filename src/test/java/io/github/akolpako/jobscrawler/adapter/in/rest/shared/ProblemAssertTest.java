package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

class ProblemAssertTest {

    private static final String RUN_NOT_FOUND = "No run r9";

    private final MockMvcTester mvc = MockMvcTester.of(
            List.of(new Endpoints()),
            builder -> builder.setControllerAdvice(new RestExceptionHandler(() -> MainLanguage.EN))
                    .build());

    @RestController
    static class Endpoints {

        @GetMapping("/problem")
        void problem() {
            throw new NotFoundException(RestRefusal.NO_RUN.with("r9"));
        }

        @GetMapping("/plain-json")
        ResponseEntity<Map<String, String>> plainJson() {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("detail", RUN_NOT_FOUND));
        }
    }

    @Test
    void isProblem_sameStatusAndDetail_passes() {
        ProblemAssert.assertThat(mvc.get().uri("/problem")).isProblem(HttpStatus.NOT_FOUND, RUN_NOT_FOUND);
    }

    @Test
    void isProblem_otherStatus_failsNamingTheRequest() {
        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() -> ProblemAssert.assertThat(mvc.get().uri("/problem"))
                        .isProblem(HttpStatus.BAD_REQUEST, RUN_NOT_FOUND))
                .withMessageContaining("status of GET /problem");
    }

    @Test
    void isProblem_otherDetail_fails() {
        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() -> ProblemAssert.assertThat(mvc.get().uri("/problem"))
                        .isProblem(HttpStatus.NOT_FOUND, "Run r1 not found"))
                .withMessageContaining("detail of GET /problem");
    }

    @Test
    void isProblem_plainJson_fails() {
        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() -> ProblemAssert.assertThat(mvc.get().uri("/plain-json"))
                        .isProblem(HttpStatus.NOT_FOUND, RUN_NOT_FOUND))
                .withMessageContaining("content type of GET /plain-json");
    }
}
