package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolResults;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationGuideQuery;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/** The guide of how to judge in an evaluation stage. */
@Component
public class EvaluationGuideTools {

    private final EvaluationGuideQuery guides;
    private final ToolResults results;

    EvaluationGuideTools(EvaluationGuideQuery guides, ToolResults results) {
        this.guides = guides;
        this.results = results;
    }

    @McpTool(
            name = "evaluation_guide",
            description = """
            How to judge in an evaluation stage: stage filter gives the verdicts on the hard rules and the answers \
            on places, stage rating the pluses, minuses, marks and summary, the company brief and the translation. \
            Read it once before the first batch of the stage and follow it. Markdown text.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = true,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false))
    CallToolResult guide(@McpToolParam(description = "filter or rating") String stage) {
        return results.call(
                "evaluation_guide", () -> guides.guide(McpKeys.parse(EvaluationStage.class, stage, "stage")));
    }
}
