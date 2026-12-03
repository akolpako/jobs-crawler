package io.github.akolpako.jobscrawler.adapter.in.mcp.config;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolResults;
import io.github.akolpako.jobscrawler.application.port.in.config.AuditTitleRulesUseCase;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.stereotype.Component;

/** The audit of the title rules; the rules themselves are the user's to edit. */
@Component
public class TitleRulesTools {

    private final AuditTitleRulesUseCase audit;
    private final ToolResults results;

    TitleRulesTools(AuditTitleRulesUseCase audit, ToolResults results) {
        this.audit = audit;
        this.results = results;
    }

    @McpTool(
            name = "title_rules_audit",
            description = """
            Audits the title rules on the titles of the stored vacancies (merged postings left out), by the saved \
            rules, worked out now. titles and passing: how many titles were judged and how many the rules let \
            through. pass: every pass word with passed (titles that pass and have it), unique (of those, titles no \
            other pass word lets through) and outcomes of those vacancies (green, yellow, red bands; filtered by a \
            hard rule; unrated: waiting, closed or of a blocked company). fail: every fail word with rejected (titles \
            with a pass word and no override that have it) and sole (of those, titles without another fail word: \
            they would pass without it). nearPasses: the titles only fail words drop, with their pass and fail \
            words. A pass word with unique 0 and nearly all vacancies red or filtered can go; a near pass that fits \
            the search is a reason for an override. Read only: the user edits the rules in the UI.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = true,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false))
    CallToolResult audit() {
        return results.call("title_rules_audit", () -> TitleAuditView.from(audit.audit()));
    }
}
