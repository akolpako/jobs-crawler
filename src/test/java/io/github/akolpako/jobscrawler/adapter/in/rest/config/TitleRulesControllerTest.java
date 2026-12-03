package io.github.akolpako.jobscrawler.adapter.in.rest.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.application.port.in.config.AuditTitleRulesUseCase;
import io.github.akolpako.jobscrawler.domain.config.FailWordUse;
import io.github.akolpako.jobscrawler.domain.config.NearPass;
import io.github.akolpako.jobscrawler.domain.config.PassWordUse;
import io.github.akolpako.jobscrawler.domain.config.TitleAudit;
import io.github.akolpako.jobscrawler.domain.config.TitleOutcomes;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.config.TitleRulesChange;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(TitleRulesController.class)
class TitleRulesControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private AuditTitleRulesUseCase audit;

    @Test
    void audit_savedRules_returnsWordsAndNearPasses() {
        given(audit.audit())
                .willReturn(new TitleAudit(
                        3,
                        1,
                        List.of(new PassWordUse("java", 1, 1, new TitleOutcomes(1, 0, 0, 0, 0))),
                        List.of(new FailWordUse("junior", 1, 1)),
                        List.of(new NearPass(
                                "vacancy-2", "Junior Java Developer", List.of("java"), List.of("junior")))));

        assertThat(mvc.get().uri("/api/title-rules/audit"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                {"titles": 3, "passing": 1,
                 "pass": [{"word": "java", "passed": 1, "unique": 1,
                           "outcomes": {"green": 1, "yellow": 0, "red": 0, "filtered": 0, "unrated": 0}}],
                 "fail": [{"word": "junior", "rejected": 1, "sole": 1}],
                 "nearPasses": [{"id": "vacancy-2", "title": "Junior Java Developer", "passWords": ["java"],
                                 "failWords": ["junior"]}]}""");
    }

    @Test
    void preview_changedRules_returnsWhatTheyChange() {
        given(audit.preview(new TitleRules(List.of("java"), List.of(), List.of())))
                .willReturn(new TitleRulesChange(2, 1));

        assertThat(mvc.post()
                        .uri("/api/title-rules/preview")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pass\": [\"java\"], \"fail\": [], \"overrides\": []}"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("{\"returns\": 2, \"rejects\": 1}");
    }

    @Test
    void preview_invalidWord_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.post()
                        .uri("/api/title-rules/preview")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pass\": [\"java\"], \"fail\": [\"*\"], \"overrides\": []}"))
                .isProblem(
                        HttpStatus.BAD_REQUEST,
                        "Invalid word in fail: '*'. Words must not be blank; '*' is allowed only at the end.");
    }
}
