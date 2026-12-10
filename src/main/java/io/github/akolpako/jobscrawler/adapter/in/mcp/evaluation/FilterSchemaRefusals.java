package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.json.schema.JsonSchemaValidator;
import io.modelcontextprotocol.server.McpServer.StatelessSyncSpecification;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import java.util.List;
import java.util.Map;
import org.springframework.ai.mcp.customizer.McpServerCustomizer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Records a call of {@code evaluation_submit_filter} that the MCP server refuses by the JSON schema of its input
 * (a verdict without {@code vacancyId} or {@code role}), like the refusals of the tool itself: the server answers
 * such a call before the tool runs. The server checks the input of every tool with one validator; this one wraps the
 * default and knows a call of the filter tool by its input schema. Other tools keep the plain check.
 */
@Component
public class FilterSchemaRefusals implements McpServerCustomizer<StatelessSyncSpecification> {

    /** How the server words a refused input to the agent; the record keeps the same text. */
    private static final String PREFIX = "Tool (" + EvaluationTools.SUBMIT_FILTER + ") input validation failed: ";

    private final ObjectProvider<List<SyncToolSpecification>> tools;
    private final EvaluationTools filter;

    FilterSchemaRefusals(ObjectProvider<List<SyncToolSpecification>> tools, EvaluationTools filter) {
        this.tools = tools;
        this.filter = filter;
    }

    @Override
    public void customize(StatelessSyncSpecification server) {
        server.jsonSchemaValidator(new Recording(McpJsonDefaults.getSchemaValidator(), filterSchema(), filter));
    }

    private Map<String, Object> filterSchema() {
        return tools.stream()
                .flatMap(List::stream)
                .map(SyncToolSpecification::tool)
                .filter(tool -> tool.name().equals(EvaluationTools.SUBMIT_FILTER))
                .map(Tool::inputSchema)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "The MCP server has no tool " + EvaluationTools.SUBMIT_FILTER + " to record refusals of"));
    }

    private record Recording(JsonSchemaValidator checks, Map<String, Object> filterSchema, EvaluationTools filter)
            implements JsonSchemaValidator {

        @Override
        public ValidationResponse validate(Map<String, Object> schema, Object structuredContent) {
            ValidationResponse response = checks.validate(schema, structuredContent);
            if (!response.valid() && schema.equals(filterSchema)) {
                filter.recordRefusal(PREFIX + response.errorMessage());
            }
            return response;
        }

        @Override
        public ValidationResponse validateSchema(Map<String, Object> schema) {
            return checks.validateSchema(schema);
        }
    }
}
