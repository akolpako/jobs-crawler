package io.github.akolpako.jobscrawler.adapter.in.mcp.company;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolResults;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.UnknownCompanyException;
import io.github.akolpako.jobscrawler.application.port.in.config.MainLanguageQuery;
import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/** Reading one company with everything stored about it, and the language the agent writes its full brief in. */
@Component
public class CompanyReadTools {

    private final QueryCompaniesUseCase query;
    private final ToolResults results;
    private final PipelineCalendar calendar;
    private final MainLanguageQuery language;

    CompanyReadTools(
            QueryCompaniesUseCase query, ToolResults results, PipelineCalendar calendar, MainLanguageQuery language) {
        this.query = query;
        this.results = results;
        this.calendar = calendar;
        this.language = language;
    }

    @McpTool(
            name = "company_get",
            description = """
            A company with its briefs (short from the rating step, full from preparing an application; stale when \
            older than three months), red flags, employer rating, interview style, aliases, and the user's block, \
            watch and target; logo is stored when the server holds the company's logo. language: the user's language (en English, de German, ru Russian); write your own texts, the full brief too, \
            in it, not in that of the vacancies or web pages; quotes stay in the language of the text.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = true,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false))
    CallToolResult get(@McpToolParam(description = "The company id, as companyId of a vacancy") String id) {
        return results.call("company_get", () -> {
            Company company = query.find(id).orElseThrow(() -> new UnknownCompanyException(id));
            return CompanyView.withLanguage(company, calendar.today(), language.mainLanguage());
        });
    }
}
