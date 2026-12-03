package io.github.akolpako.jobscrawler.adapter.in.mcp.company;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolResults;
import io.github.akolpako.jobscrawler.application.port.in.company.BriefUpdate;
import io.github.akolpako.jobscrawler.application.port.in.company.CompanyLogoUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.LogoHint;
import io.github.akolpako.jobscrawler.application.port.in.company.LogoOutcome;
import io.github.akolpako.jobscrawler.application.port.in.company.ManageCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.UnknownCompanyException;
import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/**
 * Companies and what the agent writes into them. The agent never sends a version: the server reads the company
 * again and retries on a concurrent write. Aliases, block, watch and target stay the user's.
 */
@Component
public class CompanyTools {

    /** Companies {@code company_logos_missing} gives at most in one call. */
    static final int LOGOS_PER_CALL = 20;

    private final QueryCompaniesUseCase query;
    private final ManageCompaniesUseCase manage;
    private final CompanyLogoUseCase logos;
    private final ToolResults results;
    private final PipelineCalendar calendar;

    CompanyTools(
            QueryCompaniesUseCase query,
            ManageCompaniesUseCase manage,
            CompanyLogoUseCase logos,
            ToolResults results,
            PipelineCalendar calendar) {
        this.query = query;
        this.manage = manage;
        this.logos = logos;
        this.results = results;
        this.calendar = calendar;
    }

    @McpTool(
            name = "company_get",
            description = """
            A company with its briefs (short from the rating step, full from preparing an application; stale when \
            older than three months), red flags, employer rating, interview style, aliases, and the user's block, \
            watch and target; logo is stored when the server holds the company's logo.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = true,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false))
    CallToolResult get(@McpToolParam(description = "The company id, as companyId of a vacancy") String id) {
        return results.call("company_get", () -> {
            Company company = query.find(id).orElseThrow(() -> new UnknownCompanyException(id));
            return view(company, null);
        });
    }

    @McpTool(
            name = "company_save_brief",
            description = """
            Saves a brief about a company and its findings in one call, dated today. The brief is markdown: what \
            the company does, its size, layoffs, losses or restructuring of the last 12 months, the employer \
            rating from a web search; every fact with its source and date, 'not found' where nothing was found, \
            'reviews not checked' when the search showed no rating. The findings redFlags, rating and \
            interviewStyle replace the stored ones when given and keep them when left out; an empty redFlags list \
            clears them. A recent red flag gives the company's vacancies a minus.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = false,
                            destructiveHint = true,
                            idempotentHint = true,
                            openWorldHint = false))
    CallToolResult saveBrief(
            @McpToolParam(description = "The company id") String companyId,
            @McpToolParam(description = "short (rating step) or full (preparing an application)") String kind,
            @McpToolParam(description = "The brief in markdown") String text,
            @McpToolParam(
                            description = "Red flags, rating and interview style the brief found; omit to keep the "
                                    + "stored ones",
                            required = false)
                    @Nullable
                    BriefFindingsInput findings) {
        return results.call(
                "company_save_brief", () -> view(manage.saveBrief(companyId, update(kind, text, findings)), null));
    }

    @McpTool(
            name = "company_logos_missing",
            description = """
            For the logo agent: up to 20 companies, by name, whose logo the server lacks and could not get itself: \
            no logo, no link refused for good, no posting that showed one. A company whose last link failed for a \
            while only is listed with that refusal; look for a link again. Give each one's logo with \
            company_save_logo; the list shrinks as logos are stored or refused.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = true,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false))
    CallToolResult logosMissing() {
        return results.call(
                "company_logos_missing",
                () -> logos.logosToFind(LOGOS_PER_CALL).stream()
                        .map(LogoTaskView::from)
                        .toList());
    }

    @McpTool(
            name = "company_save_logo",
            description = """
            For a company of company_logos_missing: where its logo is. website is the company's official home \
            page; the server reads it itself for the icon it declares (apple-touch-icon, or an icon of 32 pixels or \
            more), else takes the apple-touch-icon.png of the site. logoUrl only when a search result shows the \
            direct address of a square picture of the company (PNG, JPEG, GIF, WebP or ICO of at least 32 pixels; \
            not a wide logo, not SVG); it is tried first. At most three requests a call. The answer is the company \
            with logo: stored, or logoRefused with the reasons. When you found neither, call it with \
            notFound true and nothing else: the company is not listed again. After a refusal a new logoUrl is \
            tried; the same link again is refused without a request.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = false,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = true))
    CallToolResult saveLogo(
            @McpToolParam(description = "The company id") String companyId,
            @McpToolParam(
                            description = "The direct address of a square picture of the company seen in search "
                                    + "results; omit when you saw none",
                            required = false)
                    @Nullable
                    String logoUrl,
            @McpToolParam(
                            description = "The company's official home page, for example https://example.com; "
                                    + "omit when you did not find it",
                            required = false)
                    @Nullable
                    String website,
            @McpToolParam(
                            description = "true when you found neither its site nor a logo; then give nothing else",
                            required = false)
                    @Nullable
                    Boolean notFound) {
        return results.call("company_save_logo", () -> {
            if (Boolean.TRUE.equals(notFound)) {
                if (logoUrl != null || website != null) {
                    throw new InvalidValueException("notFound comes without logoUrl and website");
                }
                logos.notFound(companyId);
                return view(query.find(companyId).orElseThrow(() -> new UnknownCompanyException(companyId)), null);
            }
            LogoOutcome outcome = logos.fromAgent(companyId, new LogoHint(logoUrl, website));
            Company company = query.find(companyId).orElseThrow(() -> new UnknownCompanyException(companyId));
            return view(company, outcome instanceof LogoOutcome.Refused(String reason) ? reason : null);
        });
    }

    private static BriefUpdate update(String kind, String text, @Nullable BriefFindingsInput findings) {
        List<RedFlagInput> flags = findings == null ? null : findings.redFlags();
        EmployerRatingInput given = findings == null ? null : findings.rating();
        String interviewStyle = findings == null ? null : findings.interviewStyle();
        return new BriefUpdate(
                McpKeys.parse(BriefUpdate.Kind.class, kind, "kind"),
                text,
                flags == null
                        ? null
                        : flags.stream().map(RedFlagInput::toDomain).toList(),
                given == null ? null : given.toDomain(),
                interviewStyle == null || interviewStyle.isBlank()
                        ? null
                        : McpKeys.parse(Company.InterviewStyle.class, interviewStyle, "interviewStyle"));
    }

    private CompanyView view(Company company, @Nullable String logoRefused) {
        return CompanyView.from(company, calendar.today(), logoRefused);
    }

    @McpTool(
            name = "company_set_reapply_after",
            description = """
            Sets the date before which the user should not apply to the company again, after a rejection that \
            asks to wait; until then its new vacancies get the reapply_wait flag. Leave the date out to lift the \
            wait.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = false,
                            destructiveHint = true,
                            idempotentHint = true,
                            openWorldHint = false))
    CallToolResult setReapplyAfter(
            @McpToolParam(description = "The company id") String companyId,
            @McpToolParam(description = "ISO date, for example 2027-05-01", required = false) @Nullable String date) {
        return results.call("company_set_reapply_after", () -> {
            Company stored = manage.setReapplyAfter(companyId, date(date));
            return new ReapplyView(
                    Objects.requireNonNull(stored.id(), "stored company has no id"), stored.reapplyAfter());
        });
    }

    private static @Nullable LocalDate date(@Nullable String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.strip());
        } catch (DateTimeParseException e) {
            throw new InvalidValueException("date must be an ISO date such as 2027-05-01");
        }
    }
}
