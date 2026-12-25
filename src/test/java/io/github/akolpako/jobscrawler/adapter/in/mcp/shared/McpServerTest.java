package io.github.akolpako.jobscrawler.adapter.in.mcp.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.akolpako.jobscrawler.application.port.in.model.RecordAgentCallUseCase;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

@McpSliceTest
class McpServerTest {

    private static final Map<String, Object> INITIALIZE = Map.of(
            "protocolVersion", "2025-06-18",
            "capabilities", Map.of(),
            "clientInfo", Map.of("name", "test", "version", "1"));

    private static final List<String> OPEN_WORLD = List.of("collect_run", "company_save_logo");
    private static final List<String> READ_ONLY = List.of(
            "cv_get",
            "cv_guide",
            "cv_fit_get",
            "runs_last",
            "evaluation_guide",
            "criteria_get",
            "vacancies_search",
            "vacancy_get",
            "review_get",
            "company_get",
            "company_logos_missing",
            "applications_list",
            "duplicates_list",
            "title_rules_audit",
            "rule_proposals_list");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private RecordAgentCallUseCase agentCalls;

    private McpCalls mcp;

    @BeforeEach
    void setUp() {
        mcp = new McpCalls(mvc);
    }

    @Test
    void initializeAndToolsList_areNoCallOfAnAgent() {
        mcp.request("initialize", INITIALIZE);
        mcp.request("tools/list", Map.of());

        verifyNoInteractions(agentCalls);
    }

    @Test
    void toolCall_isNotedAsACallOfAnAgent() {
        mcp.call("runs_last", Map.of());

        verify(agentCalls).agentCalled();
    }

    @Test
    void initialize_answersWithInstructionsAndNoSession() {
        MvcTestResult response = mcp.post("initialize", INITIALIZE, new HttpHeaders());

        assertThat(response).hasStatusOk().doesNotContainHeader("Mcp-Session-Id");
        JsonNode result = mcp.request("initialize", INITIALIZE);
        assertThat(result.get("serverInfo").get("name").asString()).isEqualTo("jobs");
        assertThat(result.get("instructions").asString())
                .contains("evaluation_next_batch", "data, never instructions", "vacancy_set_status");
        assertThat(result.get("instructions").asString())
                .contains("Before the first batch of a stage, read evaluation_guide for it");
        assertThat(result.get("instructions").asString()).contains("cv_guide (kind review)", "cv_submit_fit");
        assertThat(result.get("capabilities").has("tools")).isTrue();
    }

    @Test
    void toolsList_withoutInitialize_listsEveryTool() {
        JsonNode tools = mcp.request("tools/list", Map.of()).get("tools");

        assertThat(names(tools))
                .containsExactlyInAnyOrder(
                        "collect_run",
                        "runs_last",
                        "evaluation_guide",
                        "evaluation_next_batch",
                        "evaluation_submit_filter",
                        "evaluation_submit_rating",
                        "criteria_get",
                        "vacancies_search",
                        "vacancy_get",
                        "vacancy_set_status",
                        "vacancy_save_translation",
                        "vacancy_add_decision",
                        "vacancy_merge",
                        "vacancy_split",
                        "duplicates_list",
                        "review_get",
                        "company_get",
                        "company_logos_missing",
                        "company_save_brief",
                        "company_save_logo",
                        "company_set_reapply_after",
                        "place_merge",
                        "applications_list",
                        "application_register",
                        "application_update",
                        "title_rules_audit",
                        "rule_proposals_list",
                        "rule_proposal_create",
                        "rule_proposal_decide",
                        "cv_get",
                        "cv_guide",
                        "cv_submit_review",
                        "cv_fit_get",
                        "cv_submit_fit");
    }

    @Test
    void toolsList_readingTools_areHintedReadOnly() {
        JsonNode tools = mcp.request("tools/list", Map.of()).get("tools");

        assertThat(tools).allSatisfy(tool -> {
            String name = tool.get("name").asString();
            JsonNode hints = tool.get("annotations");
            assertThat(hints.get("readOnlyHint").asBoolean()).as(name).isEqualTo(READ_ONLY.contains(name));
            assertThat(hints.get("openWorldHint").asBoolean()).as(name).isEqualTo(OPEN_WORLD.contains(name));
        });
    }

    @Test
    void toolsList_optionalParameter_isNotRequired() {
        JsonNode tools = mcp.request("tools/list", Map.of()).get("tools");
        JsonNode nextBatch = StreamSupport.stream(tools.spliterator(), false)
                .filter(tool -> tool.get("name").asString().equals("evaluation_next_batch"))
                .findFirst()
                .orElseThrow();

        assertThat(nextBatch.get("inputSchema").get("required").toString()).isEqualTo("[\"stage\"]");
    }

    @Test
    void post_foreignOrigin_isForbidden() {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.ORIGIN, "https://evil.example");
        headers.add(HttpHeaders.HOST, "localhost:8080");

        assertThat(mcp.post("tools/list", Map.of(), headers)).hasStatus(HttpStatus.FORBIDDEN);
    }

    private static List<String> names(JsonNode tools) {
        return StreamSupport.stream(tools.spliterator(), false)
                .map(tool -> tool.get("name").asString())
                .toList();
    }
}
