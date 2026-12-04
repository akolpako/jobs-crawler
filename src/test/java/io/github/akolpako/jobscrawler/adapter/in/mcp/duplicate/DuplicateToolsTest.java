package io.github.akolpako.jobscrawler.adapter.in.mcp.duplicate;

import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpCalls;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpSliceTest;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolCallAssert;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.DuplicatePair;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.MergeDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.QueryDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.JournalVerdict;
import io.github.akolpako.jobscrawler.domain.duplicate.PairRule;
import io.github.akolpako.jobscrawler.domain.duplicate.PairVerdict;
import io.github.akolpako.jobscrawler.domain.duplicate.UserVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.fixture.DuplicateDecisionFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyRefusal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@McpSliceTest
class DuplicateToolsTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private MergeDuplicatesUseCase duplicates;

    @Autowired
    private QueryDuplicatesUseCase query;

    private McpCalls mcp;

    @BeforeEach
    void setUp() {
        mcp = new McpCalls(mvc);
    }

    private static Vacancy primaryOnTwoSites() {
        return VacancyFixture.create()
                .rated(Band.GREEN, 1)
                .alsoOn("linkedin", "4000000101")
                .build();
    }

    private static DuplicateDecision doubtful() {
        return DuplicateDecisionFixture.checked()
                .withVerdict(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TEXT)
                .build();
    }

    @Test
    void list_verdicts_givesThePairsWithTheirLatestDecisionAndCheck() {
        Paging firstPage = new Paging(0, DuplicateTools.PAGE_SIZE);
        DuplicateDecision merged =
                DuplicateDecisionFixture.byUser(UserVerdict.MERGED).build();
        Vacancy earlier =
                VacancyFixture.create().withId("vacancy-2").rated(Band.GREEN, 1).build();
        given(query.pairs(Set.of(JournalVerdict.MERGED, JournalVerdict.DOUBTFUL), firstPage))
                .willReturn(
                        new ResultPage<>(List.of(new DuplicatePair(merged, doubtful(), null, earlier)), firstPage, 1));

        ToolCallAssert.assertThat(mcp.call("duplicates_list", Map.of("verdicts", List.of("merged", "doubtful"))))
                .isJson("""
                        {"pairs": [{"decision": {"at": "2026-11-14T08:00:00Z", "by": "user",
                                                 "vacancyId": "vacancy-1", "otherId": "vacancy-2",
                                                 "verdict": "merged", "rule": "user"},
                                    "checked": {"at": "2026-11-14T08:00:00Z", "by": "system",
                                                "vacancyId": "vacancy-1", "otherId": "vacancy-2",
                                                "verdict": "doubtful", "rule": "similar_text",
                                                "signals": {"containment": 0.95, "lengthRatio": 0.9, "words": 400,
                                                            "otherWords": 420, "title": "same",
                                                            "levelConflict": false, "place": "same",
                                                            "reference": "none", "sameSite": false,
                                                            "otherListed": false, "otherStatus": "open"},
                                                "threshold": 0.9},
                                    "other": {"id": "vacancy-2", "role": "Senior Software Engineer",
                                              "company": "Example AG", "city": "Bern", "status": "new",
                                              "sources": [{"source": "jobsch",
                                                           "url": "https://www.jobs.ch/en/vacancies/detail/a1/",
                                                           "postedAt": "2026-11-13"}]}}],
                         "page": 0, "size": 50, "total": 1}""");
    }

    @Test
    void list_serverDecidedLast_hasNoSeparateCheck() {
        Paging secondPage = new Paging(1, DuplicateTools.PAGE_SIZE);
        DuplicateDecision decision = doubtful();
        given(query.pairs(Set.of(), secondPage))
                .willReturn(
                        new ResultPage<>(List.of(new DuplicatePair(decision, decision, null, null)), secondPage, 51));

        ToolCallAssert.assertThat(mcp.call("duplicates_list", Map.of("page", 1)))
                .containsJson("""
                {"pairs": [{"decision": {"verdict": "doubtful"}}], "page": 1, "total": 51}""");
    }

    @Test
    void list_unknownVerdict_isAnError() {
        ToolCallAssert.assertThat(mcp.call("duplicates_list", Map.of("verdicts", List.of("maybe"))))
                .isError(
                        "Unbekannter Wert für verdict: „maybe“, erwartet einer von [merged, merged_hidden, parallel, reposted, "
                                + "doubtful, none, not_duplicate, split]");
    }

    @Test
    void merge_linkedVacancy_returnsThePrimaryWithItsPostings() {
        given(duplicates.merge("v2", null, Actor.AGENT)).willReturn(primaryOnTwoSites());

        ToolCallAssert.assertThat(mcp.call("vacancy_merge", Map.of("id", "v2"))).isJson("""
                {"id": "v1", "role": "Senior Software Engineer", "company": "Example AG", "city": "Bern",
                 "status": "new",
                 "sources": [{"source": "jobsch", "url": "https://www.jobs.ch/en/vacancies/detail/a1/",
                              "postedAt": "2026-11-13"},
                             {"source": "linkedin", "url": "https://linkedin.example/4000000101",
                              "postedAt": "2026-11-13"}]}""");
    }

    @Test
    void merge_into_mergesIntoTheNamedVacancy() {
        given(duplicates.merge("v2", "v1", Actor.AGENT)).willReturn(primaryOnTwoSites());

        ToolCallAssert.assertThat(mcp.call("vacancy_merge", Map.of("id", "v2", "into", "v1")))
                .containsJson("{\"id\": \"v1\"}");
    }

    @Test
    void merge_vacancyTheUserWorksOn_isAnErrorWithTheReason() {
        given(duplicates.merge("v2", null, Actor.AGENT))
                .willThrow(new IllegalTransitionException(VacancyRefusal.IN_USER_WORK.with("v2", "SHORTLISTED")));

        ToolCallAssert.assertThat(mcp.call("vacancy_merge", Map.of("id", "v2")))
                .isError(
                        "Stelle v2 ist SHORTLISTED: der Benutzer arbeitet an ihr, sie wird nicht zusammengeführt; lehnen Sie sie stattdessen ab");
    }

    @Test
    void split_merged_returnsTheVacancyBackInTheEvaluation() {
        given(duplicates.split("v2", Actor.AGENT))
                .willReturn(VacancyFixture.create().withId("v2").fetched().build());

        ToolCallAssert.assertThat(mcp.call("vacancy_split", Map.of("id", "v2")))
                .containsJson("{\"id\": \"v2\", \"status\": \"fetched\"}");
    }

    @Test
    void split_notMerged_isAnErrorWithTheReason() {
        given(duplicates.split("v2", Actor.AGENT))
                .willThrow(
                        new IllegalTransitionException(VacancyRefusal.UNEXPECTED_STATUS.with("v2", "NEW", "[MERGED]")));

        ToolCallAssert.assertThat(mcp.call("vacancy_split", Map.of("id", "v2")))
                .isError("Stelle v2 ist NEW, erwartet [MERGED]");
    }
}
