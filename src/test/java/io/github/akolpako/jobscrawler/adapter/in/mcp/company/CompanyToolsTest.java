package io.github.akolpako.jobscrawler.adapter.in.mcp.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpCalls;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpSliceTest;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolCallAssert;
import io.github.akolpako.jobscrawler.adapter.out.model.Schemas;
import io.github.akolpako.jobscrawler.application.port.in.company.BriefUpdate;
import io.github.akolpako.jobscrawler.application.port.in.company.CompanyLogoUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.LogoHint;
import io.github.akolpako.jobscrawler.application.port.in.company.LogoOutcome;
import io.github.akolpako.jobscrawler.application.port.in.company.ManageCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.UnknownCompanyException;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.Company.InterviewStyle;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.JsonNode;

@McpSliceTest
class CompanyToolsTest {

    private static final Company STORED = CompanyFixture.create().build();
    private static final String LOGO_URL = "https://example.com/apple-touch-icon.png";
    private static final Company WITH_LOGO = CompanyFixture.create()
            .withLogoStored(LOGO_URL, Instant.parse("2026-11-15T08:00:00Z"))
            .build();

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private QueryCompaniesUseCase query;

    @Autowired
    private ManageCompaniesUseCase manage;

    @Autowired
    private CompanyLogoUseCase logos;

    private McpCalls mcp;

    @BeforeEach
    void setUp() {
        mcp = new McpCalls(mvc);
    }

    @Test
    void get_storedCompany_returnsBriefsAndTheUsersFields() {
        Company company = CompanyFixture.create()
                .withAliases("Example Post")
                .withBlocked("Body leasing")
                .withTarget("Bern", null)
                .withInterviewStyle(InterviewStyle.PRACTICAL)
                .withRating(3.9, 412, "kununu")
                .withBrief(new Company.Briefs(new Company.Brief("## Summary", LocalDate.of(2026, 10, 1)), null))
                .withReapplyAfter(LocalDate.of(2027, 5, 1))
                .build();
        given(query.find("company-1")).willReturn(Optional.of(company));

        ToolCallAssert.assertThat(mcp.call("company_get", Map.of("id", "company-1")))
                .isJson("""
                {"id": "company-1", "name": "Example Post AG", "aliases": ["Example Post"],
                 "blocked": "Body leasing", "watch": false, "target": {"city": "Bern"},
                 "interviewStyle": "practical",
                 "redFlags": [], "rating": {"value": 3.9, "reviews": 412, "source": "kununu"},
                 "shortBrief": {"text": "## Summary", "checkedAt": "2026-10-01", "stale": false},
                 "reapplyAfter": "2027-05-01", "language": "de"}""");
    }

    @Test
    void get_unknownCompany_answersError() {
        given(query.find("nope")).willReturn(Optional.empty());

        ToolCallAssert.assertThat(mcp.call("company_get", Map.of("id", "nope")))
                .isError("Unbekanntes Unternehmen „nope“");
    }

    @Test
    void saveBrief_withFindings_savesThemWithTheBrief() {
        given(manage.saveBrief(any(), any())).willReturn(STORED);

        ToolCallAssert.assertThat(mcp.call(
                        "company_save_brief",
                        Map.of(
                                "companyId", "company-1",
                                "kind", "short",
                                "text", "## Summary\nPayments.",
                                "findings",
                                        Map.of(
                                                "redFlags",
                                                List.of(Map.of(
                                                        "fact",
                                                        "Layoffs",
                                                        "source",
                                                        "https://example.org",
                                                        "date",
                                                        "2026-03")),
                                                "rating",
                                                Map.of("value", 3.9, "source", "kununu"),
                                                "interviewStyle",
                                                "leetcode"))))
                .containsJson("{\"id\": \"company-1\"}");

        verify(manage)
                .saveBrief(
                        "company-1",
                        new BriefUpdate(
                                BriefUpdate.Kind.SHORT,
                                "## Summary\nPayments.",
                                List.of(new Company.RedFlag("Layoffs", "https://example.org", YearMonth.of(2026, 3))),
                                new Company.EmployerRating(3.9, null, "kununu"),
                                InterviewStyle.LEETCODE));
    }

    @Test
    void saveBrief_briefOnly_keepsTheStoredFindings() {
        given(manage.saveBrief(any(), any())).willReturn(STORED);

        mcp.call("company_save_brief", Map.of("companyId", "company-1", "kind", "full", "text", "## Full"));

        verify(manage).saveBrief("company-1", new BriefUpdate(BriefUpdate.Kind.FULL, "## Full", null, null, null));
    }

    @Test
    void saveBrief_textInAnotherLanguageThanTheUsers_isRefusedNamingIt() {
        ToolCallAssert.assertThat(mcp.call(
                        "company_save_brief",
                        Map.of(
                                "companyId",
                                "company-1",
                                "kind",
                                "short",
                                "text",
                                "The company builds software for logistics and is based in Bern.")))
                .isError("Nicht gespeichert: Der Steckbrief ist nicht auf Deutsch, der Sprache des Nutzers, "
                        + "geschrieben. Text und findings auf Deutsch schreiben, Angaben anderssprachiger Seiten "
                        + "dabei übertragen, und company_save_brief erneut aufrufen");
        verify(manage, never()).saveBrief(any(), any());
    }

    @Test
    void saveBrief_redFlagDateNotAMonth_answersError() {
        ToolCallAssert.assertThat(mcp.call(
                        "company_save_brief",
                        Map.of(
                                "companyId",
                                "company-1",
                                "kind",
                                "short",
                                "text",
                                "## Summary",
                                "findings",
                                Map.of(
                                        "redFlags",
                                        List.of(Map.of(
                                                "fact",
                                                "Layoffs",
                                                "source",
                                                "https://example.org",
                                                "date",
                                                "March"))))))
                .isError("Das Datum einer Warnung muss ein Monat wie 2026-03 sein");
        verifyNoInteractions(manage);
    }

    @Test
    void get_companyWithLogo_saysItIsStored() {
        given(query.find("company-1")).willReturn(Optional.of(WITH_LOGO));

        ToolCallAssert.assertThat(mcp.call("company_get", Map.of("id", "company-1")))
                .containsJson("{\"id\": \"company-1\", \"logo\": \"stored\"}");
    }

    @Test
    void logosMissing_companiesToFind_listsThemWithALinkThatFailedForAWhile() {
        given(logos.logosToFind(20))
                .willReturn(List.of(
                        STORED,
                        CompanyFixture.create()
                                .withId("company-2")
                                .withName("Aare Data AG")
                                .withLogoFailing(LOGO_URL, 1, Instant.parse("2026-11-15T08:00:00Z"))
                                .build()));

        ToolCallAssert.assertThat(mcp.call("company_logos_missing", Map.of())).isJson("""
                [{"id": "company-1", "name": "Example Post AG", "aliases": []},
                 {"id": "company-2", "name": "Aare Data AG", "aliases": [],
                  "refused": {"link": "https://example.com/apple-touch-icon.png", "reason": "answered HTTP 503",
                              "attempts": 1}}]""");
    }

    @Test
    void saveLogo_logoTaken_answersTheCompanyWithItsLogo() {
        given(logos.fromAgent(any(), any())).willReturn(new LogoOutcome.Stored(LOGO_URL));
        given(query.find("company-1")).willReturn(Optional.of(WITH_LOGO));

        ToolCallAssert.assertThat(mcp.call(
                        "company_save_logo",
                        Map.of("companyId", "company-1", "logoUrl", LOGO_URL, "website", "example.com")))
                .containsJson("{\"id\": \"company-1\", \"logo\": \"stored\"}");

        verify(logos).fromAgent("company-1", new LogoHint(LOGO_URL, "example.com"));
    }

    @Test
    void saveLogo_logoRefused_answersTheReasons() {
        given(logos.fromAgent(any(), any())).willReturn(new LogoOutcome.Refused(LOGO_URL + ": answered HTTP 404"));
        given(query.find("company-1")).willReturn(Optional.of(STORED));

        ToolCallAssert.assertThat(mcp.call("company_save_logo", Map.of("companyId", "company-1", "logoUrl", LOGO_URL)))
                .containsJson("{\"logoRefused\": \"" + LOGO_URL + ": answered HTTP 404\"}");
    }

    @Test
    void saveLogo_companyWithLogoAndANewLink_answersTheReplacedLogoWithoutNote() {
        given(logos.fromAgent(any(), any())).willReturn(new LogoOutcome.Stored(LOGO_URL));
        given(query.find("company-1")).willReturn(Optional.of(WITH_LOGO));

        ToolCallAssert.assertThat(mcp.call("company_save_logo", Map.of("companyId", "company-1", "logoUrl", LOGO_URL)))
                .containsJson("{\"logo\": \"stored\"}")
                .hasNoFields("logoRefused", "logoNote");
    }

    @Test
    void saveLogo_noLinkReplacesTheStoredLogo_saysItStaysWithTheReasons() {
        given(logos.fromAgent(any(), any())).willReturn(new LogoOutcome.NotReplaced(LOGO_URL + ": answered HTTP 404"));
        given(query.find("company-1")).willReturn(Optional.of(WITH_LOGO));

        ToolCallAssert.assertThat(mcp.call("company_save_logo", Map.of("companyId", "company-1", "logoUrl", LOGO_URL)))
                .containsJson("""
                        {"logo": "stored", "logoRefused": "%s: answered HTTP 404",
                         "logoNote": "not replaced: no link gave a picture, the stored logo stays"}""".formatted(LOGO_URL));
    }

    @Test
    void saveLogo_linkOfTheStoredLogo_saysItIsAlreadyStoredFromIt() {
        given(logos.fromAgent(any(), any())).willReturn(new LogoOutcome.AlreadyFrom(LOGO_URL));
        given(query.find("company-1")).willReturn(Optional.of(WITH_LOGO));

        ToolCallAssert.assertThat(mcp.call("company_save_logo", Map.of("companyId", "company-1", "logoUrl", LOGO_URL)))
                .containsJson("""
                        {"logo": "stored", "logoNote": "already stored from %s; nothing was downloaded"}""".formatted(LOGO_URL));
    }

    @Test
    void saveLogo_notFound_marksTheCompany() {
        given(query.find("company-1")).willReturn(Optional.of(STORED));

        ToolCallAssert.assertThat(mcp.call("company_save_logo", Map.of("companyId", "company-1", "notFound", true)))
                .containsJson("{\"id\": \"company-1\"}");

        verify(logos).notFound("company-1");
    }

    @Test
    void saveLogo_notFoundWithALink_answersError() {
        ToolCallAssert.assertThat(mcp.call(
                        "company_save_logo", Map.of("companyId", "company-1", "notFound", true, "logoUrl", LOGO_URL)))
                .isError("notFound kommt ohne logoUrl und website");
        verifyNoInteractions(logos);
    }

    @Test
    void saveLogo_withoutLinkOrWebsite_answersError() {
        ToolCallAssert.assertThat(mcp.call("company_save_logo", Map.of("companyId", "company-1")))
                .isError("logo braucht eine logoUrl, eine website oder beides");
        verifyNoInteractions(logos);
    }

    @Test
    void saveLogo_unknownCompany_answersError() {
        given(logos.fromAgent(any(), any())).willThrow(new UnknownCompanyException("nope"));

        ToolCallAssert.assertThat(mcp.call("company_save_logo", Map.of("companyId", "nope", "logoUrl", LOGO_URL)))
                .isError("Unbekanntes Unternehmen „nope“");
    }

    @Test
    void saveBrief_unknownCompany_answersError() {
        given(manage.saveBrief(any(), any())).willThrow(new UnknownCompanyException("nope"));

        ToolCallAssert.assertThat(mcp.call(
                        "company_save_brief", Map.of("companyId", "nope", "kind", "short", "text", "## Summary")))
                .isError("Unbekanntes Unternehmen „nope“");
    }

    @Test
    void setReapplyAfter_date_isSet() {
        given(manage.setReapplyAfter("company-1", LocalDate.of(2027, 5, 1)))
                .willReturn(CompanyFixture.create()
                        .withReapplyAfter(LocalDate.of(2027, 5, 1))
                        .build());

        ToolCallAssert.assertThat(
                        mcp.call("company_set_reapply_after", Map.of("companyId", "company-1", "date", "2027-05-01")))
                .isJson("{\"id\": \"company-1\", \"reapplyAfter\": \"2027-05-01\"}");
    }

    @Test
    void setReapplyAfter_noDate_liftsTheWait() {
        given(manage.setReapplyAfter("company-1", null)).willReturn(STORED);

        ToolCallAssert.assertThat(mcp.call("company_set_reapply_after", Map.of("companyId", "company-1")))
                .isJson("{\"id\": \"company-1\"}");
    }

    @Test
    void toolsList_saveBrief_hasFieldsOfBuiltInBriefAndCompanyAndKind() {
        JsonNode tools = mcp.request("tools/list", Map.of()).get("tools");
        JsonNode input = StreamSupport.stream(tools.spliterator(), false)
                .filter(tool -> tool.get("name").asString().equals("company_save_brief"))
                .findFirst()
                .orElseThrow()
                .get("inputSchema");

        Set<String> builtIn = Schemas.fieldsOf(Schemas.read("save_brief"));
        builtIn.addAll(Set.of(".companyId", ".kind"));
        assertThat(Schemas.fieldsOf(input)).isEqualTo(builtIn);
    }
}
