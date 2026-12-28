package io.github.akolpako.jobscrawler.adapter.in.rest.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.fake.FixedCalendar;
import io.github.akolpako.jobscrawler.application.port.in.company.CompanyLogoUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.ManageCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.UnknownCompanyException;
import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import io.github.akolpako.jobscrawler.application.port.out.company.DuplicateCompanyException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.CompanyEdit;
import io.github.akolpako.jobscrawler.domain.company.CompanyRefusal;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@RestSliceTest
class CompanyControllerTest {

    private static final String NAME_TAKEN = "urn:jobs-crawler:problem:name-taken";
    private static final Instant NOW = Instant.parse("2026-11-15T12:00:00Z");
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G'};
    private static final byte[] OTHER_PNG = {(byte) 0x89, 'P', 'N', 'G', 2};
    private static final String PNG_ETAG = "\"0f4636c78f65d3639ece5a064b5ae753\"";
    private static final Company POST = CompanyFixture.create()
            .withId("c1")
            .withName("Example Post")
            .withAliases("Muster Post")
            .withTarget("Bern", null)
            .withWatch()
            .withBrief(new Company.Briefs(
                    new Company.Brief(
                            "## Summary",
                            LocalDate.of(2026, 7, 1),
                            List.of(
                                    new Company.WebPage("https://example.com/news", "News"),
                                    new Company.WebPage("https://example.com/about", null)),
                            List.of("<div>Example Post news</div>")),
                    null))
            .withVersion(4L)
            .build();

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private PipelineCalendar calendar;

    @Autowired
    private QueryCompaniesUseCase query;

    @Autowired
    private ManageCompaniesUseCase manage;

    @Autowired
    private CompanyLogoUseCase logos;

    @BeforeEach
    void standTheCalendar() {
        new FixedCalendar(NOW, FixedCalendar.ZURICH).stub(calendar);
    }

    @Test
    void list_storedCompanies_returnsThemWithBriefsAndVersion() {
        given(query.list()).willReturn(List.of(POST));

        assertThat(mvc.get().uri("/api/companies")).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                [{"id": "c1", "name": "Example Post", "aliases": ["Muster Post"], "blocked": null,
                  "watch": true,
                  "target": {"city": "Bern", "careersUrl": null}, "interviewStyle": "unknown", "redFlags": [],
                  "rating": null,
                  "shortBrief": {"text": "## Summary", "checkedAt": "2026-07-01", "stale": true,
                    "sources": [{"url": "https://example.com/news", "title": "News"},
                      {"url": "https://example.com/about", "title": null}],
                    "searchSuggestions": ["<div>Example Post news</div>"]},
                  "fullBrief": null, "reapplyAfter": null, "logo": false, "version": 4}]""");
    }

    @Test
    void logos_companiesWithLogo_listsTheirIds() {
        given(logos.companiesWithLogo()).willReturn(List.of("c1", "c7"));

        assertThat(mvc.get().uri("/api/companies/logos"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                ["c1", "c7"]""");
    }

    @Test
    void recheckLogos_siteRefusalsForgotten_answersTheCompaniesListedAgain() {
        given(logos.recheckSiteRefusals()).willReturn(List.of("Brienz Banking", "Arvenholz"));

        assertThat(mvc.post().uri("/api/companies/logos/recheck"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                {"listedAgain": 2, "companies": ["Brienz Banking", "Arvenholz"]}""");
    }

    @Test
    void logo_stored_returnsThePngToRevalidateByItsETag() {
        given(logos.logo("c1")).willReturn(Optional.of(PNG));

        assertThat(mvc.get().uri("/api/companies/c1/logo"))
                .hasStatusOk()
                .hasContentType(MediaType.IMAGE_PNG)
                .hasHeader("Cache-Control", "no-cache, private")
                .hasHeader("ETag", PNG_ETAG)
                .body()
                .isEqualTo(PNG);
    }

    @Test
    void logo_unchangedSinceTheBrowserCachedIt_returnsNotModified() {
        given(logos.logo("c1")).willReturn(Optional.of(PNG));

        assertThat(mvc.get().uri("/api/companies/c1/logo").header("If-None-Match", PNG_ETAG))
                .hasStatus(HttpStatus.NOT_MODIFIED);
    }

    @Test
    void logo_replacedSinceTheBrowserCachedIt_returnsTheNewPng() {
        given(logos.logo("c1")).willReturn(Optional.of(OTHER_PNG));

        assertThat(mvc.get().uri("/api/companies/c1/logo").header("If-None-Match", PNG_ETAG))
                .hasStatusOk()
                .body()
                .isEqualTo(OTHER_PNG);
    }

    @Test
    void logo_none_returnsNotFound() {
        given(logos.logo("c1")).willReturn(Optional.empty());

        ProblemAssert.assertThat(mvc.get().uri("/api/companies/c1/logo"))
                .isProblem(HttpStatus.NOT_FOUND, "Company c1 has no logo");
    }

    @Test
    void logo_unknownCompany_returnsNotFound() {
        given(logos.logo("c9")).willThrow(new UnknownCompanyException("c9"));

        ProblemAssert.assertThat(mvc.get().uri("/api/companies/c9/logo"))
                .isProblem(HttpStatus.NOT_FOUND, "Unknown company 'c9'");
    }

    @Test
    void get_unknownId_returnsNotFound() {
        given(query.find("c9")).willReturn(Optional.empty());

        ProblemAssert.assertThat(mvc.get().uri("/api/companies/c9")).isProblem(HttpStatus.NOT_FOUND, "No company c9");
    }

    @Test
    void create_userFields_returnsCreated() {
        CompanyEdit edit =
                new CompanyEdit("Example Post", List.of("Muster Post"), null, false, new Company.Target("Bern", null));
        given(manage.create(edit)).willReturn(POST);

        assertThat(mvc.post()
                        .uri("/api/companies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                {"name": " Example Post ", "aliases": ["Muster Post"], "target": {"city": "Bern"}}"""))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"id": "c1", "version": 4}""");
    }

    @Test
    void create_sameName_returnsConflict() {
        given(manage.create(any())).willThrow(new DuplicateCompanyException("Example Post", new RuntimeException()));

        MvcTestResult result = mvc.post()
                .uri("/api/companies")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Example Post\"}")
                .exchange();

        ProblemAssert.assertThat(result)
                .isProblem(HttpStatus.CONFLICT, "A company named like 'Example Post' is already stored");
        assertThat(result).bodyJson().extractingPath("$.type").isEqualTo(NAME_TAKEN);
    }

    @Test
    void create_blockWithoutReason_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.post()
                        .uri("/api/companies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Example Post\", \"blocked\": {}}"))
                .isProblem(HttpStatus.BAD_REQUEST, "blocked.reason is required");
        verifyNoInteractions(manage);
    }

    @Test
    void put_blockAndWatch_editsWithVersion() {
        given(manage.edit(eq("c1"), any(), anyLong())).willReturn(POST);

        mvc.put()
                .uri("/api/companies/c1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                {"name": "Example Post", "aliases": [], "blocked": {"reason": "Consulting"},
                 "watch": true, "version": 4}""")
                .exchange();

        verify(manage)
                .edit(
                        "c1",
                        new CompanyEdit("Example Post", List.of(), new Company.Block("Consulting"), true, null),
                        4L);
    }

    @Test
    void put_noVersion_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/companies/c1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Example Post\"}"))
                .isProblem(HttpStatus.BAD_REQUEST, "version is required");
    }

    @Test
    void put_staleVersion_returnsConflict() {
        given(manage.edit(eq("c1"), any(), anyLong()))
                .willThrow(new ConcurrentUpdateException(StoreRefusal.COMPANY_CHANGED.with("c1")));

        MvcTestResult result = mvc.put()
                .uri("/api/companies/c1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Example Post\", \"version\": 3}")
                .exchange();

        ProblemAssert.assertThat(result)
                .isProblem(HttpStatus.CONFLICT, "Company c1 changed since it was read, or is gone");
        assertThat(result).bodyJson().doesNotHavePath("$.type");
    }

    @Test
    void put_takenName_returnsNameTakenConflict() {
        given(manage.edit(eq("c1"), any(), anyLong())).willThrow(new DuplicateCompanyException("Bigtech"));

        MvcTestResult result = mvc.put()
                .uri("/api/companies/c1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Bigtech\", \"version\": 3}")
                .exchange();

        ProblemAssert.assertThat(result)
                .isProblem(HttpStatus.CONFLICT, "A company named like 'Bigtech' is already stored");
        assertThat(result).bodyJson().extractingPath("$.type").isEqualTo(NAME_TAKEN);
    }

    @Test
    void put_unknownCompany_returnsNotFound() {
        given(manage.edit(eq("c9"), any(), anyLong())).willThrow(new UnknownCompanyException("c9"));

        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/companies/c9")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Example Post\", \"version\": 3}"))
                .isProblem(HttpStatus.NOT_FOUND, "Unknown company 'c9'");
    }

    @Test
    void merge_otherCompany_returnsKeptOne() {
        given(manage.merge("c1", "c2")).willReturn(POST);

        assertThat(mvc.post()
                        .uri("/api/companies/c1/merge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyId\": \"c2\"}"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"id": "c1", "aliases": ["Muster Post"]}""");
    }

    @Test
    void merge_refused_returnsBadRequest() {
        given(manage.merge("c1", "c1"))
                .willThrow(new InvalidValueException(CompanyRefusal.INVALID_SUFFIX.with("Self")));

        ProblemAssert.assertThat(mvc.post()
                        .uri("/api/companies/c1/merge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyId\": \"c1\"}"))
                .isProblem(HttpStatus.BAD_REQUEST, "Invalid company suffix: 'Self'");
    }
}
