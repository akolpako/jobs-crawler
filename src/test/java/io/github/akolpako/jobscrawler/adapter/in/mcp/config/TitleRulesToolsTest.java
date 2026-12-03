package io.github.akolpako.jobscrawler.adapter.in.mcp.config;

import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpCalls;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpSliceTest;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolCallAssert;
import io.github.akolpako.jobscrawler.application.port.in.config.AuditTitleRulesUseCase;
import io.github.akolpako.jobscrawler.domain.config.FailWordUse;
import io.github.akolpako.jobscrawler.domain.config.NearPass;
import io.github.akolpako.jobscrawler.domain.config.PassWordUse;
import io.github.akolpako.jobscrawler.domain.config.TitleAudit;
import io.github.akolpako.jobscrawler.domain.config.TitleOutcomes;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@McpSliceTest
class TitleRulesToolsTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private AuditTitleRulesUseCase audit;

    private McpCalls mcp;

    @BeforeEach
    void setUp() {
        mcp = new McpCalls(mvc);
    }

    @Test
    void audit_savedRules_givesWordsAndNearPasses() {
        given(audit.audit())
                .willReturn(new TitleAudit(
                        3,
                        1,
                        List.of(new PassWordUse("java", 1, 0, new TitleOutcomes(0, 0, 1, 0, 0))),
                        List.of(new FailWordUse("junior", 1, 1)),
                        List.of(new NearPass(
                                "vacancy-2", "Junior Java Developer", List.of("java"), List.of("junior")))));

        ToolCallAssert.assertThat(mcp.call("title_rules_audit")).isJson("""
                {"titles": 3, "passing": 1,
                 "pass": [{"word": "java", "passed": 1, "unique": 0,
                           "outcomes": {"green": 0, "yellow": 0, "red": 1, "filtered": 0, "unrated": 0}}],
                 "fail": [{"word": "junior", "rejected": 1, "sole": 1}],
                 "nearPasses": [{"id": "vacancy-2", "title": "Junior Java Developer", "passWords": ["java"],
                                 "failWords": ["junior"]}]}""");
    }
}
