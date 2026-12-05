package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpCalls;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpSliceTest;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolCallAssert;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationGuideQuery;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@McpSliceTest
class EvaluationGuideToolsTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private EvaluationGuideQuery guides;

    private McpCalls mcp;

    @BeforeEach
    void setUp() {
        mcp = new McpCalls(mvc);
    }

    @ParameterizedTest
    @CsvSource({"filter, FILTER", "rating, RATING"})
    void guide_stage_returnsTheGuideOfTheStage(String stage, EvaluationStage expected) {
        ToolCallAssert.assertThat(mcp.call("evaluation_guide", Map.of("stage", stage)))
                .isText(guides.guide(expected));
    }

    @Test
    void guide_unknownStage_isRefused() {
        ToolCallAssert.assertThat(mcp.call("evaluation_guide", Map.of("stage", "rate")))
                .isError("Unbekannter Wert für stage: „rate“, erwartet einer von [filter, rating]");
    }
}
