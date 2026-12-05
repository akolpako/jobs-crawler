package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.application.port.in.model.ModelSpending;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelUsageQuery;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(ModelUsageController.class)
class ModelUsageControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private ModelUsageQuery usage;

    @Test
    void usage_noDays_takesThirty() {
        given(usage.usage(30)).willReturn(new ModelSpending(30, 3, new BigDecimal("0.92"), 1));

        assertThat(mvc.get().uri("/api/model/usage")).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"days": 30, "runs": 3, "costUsd": 0.92, "unpricedRuns": 1}""");
    }
}
