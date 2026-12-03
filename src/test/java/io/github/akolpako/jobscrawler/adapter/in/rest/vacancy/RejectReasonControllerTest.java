package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.application.port.in.vacancy.DecideUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.ReasonInUse;
import io.github.akolpako.jobscrawler.domain.evaluation.RejectReason;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(RejectReasonController.class)
class RejectReasonControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private DecideUseCase decide;

    @Test
    void reasons_ofCriteria_returnsThemInOrder() {
        given(decide.rejectReasons())
                .willReturn(List.of(
                        new ReasonInUse(new RejectReason("minus_2", "Consulting"), 3),
                        new ReasonInUse(new RejectReason("language", "Language"), 0),
                        new ReasonInUse(RejectReason.other(), 1)));

        assertThat(mvc.get().uri("/api/reject-reasons"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                [{"key": "minus_2", "label": "Consulting", "recent": 3},
                 {"key": "language", "label": "Language", "recent": 0},
                 {"key": "other", "label": "Other", "recent": 1}]""");
    }
}
