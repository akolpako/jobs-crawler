package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.application.port.in.cv.CheckCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvFit;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.domain.cv.CvFinding;
import io.github.akolpako.jobscrawler.domain.cv.CvKeyword;
import io.github.akolpako.jobscrawler.domain.cv.KeywordSource;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(CvFitController.class)
class CvFitControllerTest {

    private static final String NO_VALUES = """
            "level": null, "chars": null, "pagesWithoutText": [], "unmapped": null, "email": null, "phone": null,
            "linkedin": null, "found": [], "missing": [], "formats": [], "ranges": null, "descending": null,
            "pages": null, "words": null, "fonts": [], "count": null, "columns": null, "tables": null,
            "textBoxes": null, "examples": [], "size": null""";

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private CheckCvUseCase checks;

    @Test
    void get_withCv_returnsFindings() {
        given(checks.fit("vacancy-1"))
                .willReturn(new CvFit(
                        true,
                        List.of(
                                new CvFinding.Keywords(
                                        KeywordSource.SHAPE,
                                        List.of(new CvKeyword("AWS", null, true), new CvKeyword("K8s", null, false))),
                                new CvFinding.LanguageMatch("de", "en"),
                                new CvFinding.Headline(false))));

        assertThat(mvc.get().uri("/api/vacancies/vacancy-1/cv-fit"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("{\"cv\": true, \"findings\": ["
                        + "{\"key\": \"keywords\", \"severity\": \"info\", " + NO_VALUES
                        + ", \"language\": null, \"vacancyLanguage\": null, \"source\": \"shape\", \"keywords\": ["
                        + "{\"term\": \"AWS\", \"importance\": null, \"found\": true},"
                        + "{\"term\": \"K8s\", \"importance\": null, \"found\": false}]},"
                        + "{\"key\": \"language_match\", \"severity\": \"info\", " + NO_VALUES
                        + ", \"language\": \"en\", \"vacancyLanguage\": \"de\", \"source\": null, \"keywords\": []},"
                        + "{\"key\": \"headline\", \"severity\": \"info\", " + NO_VALUES
                        + ", \"language\": null, \"vacancyLanguage\": null, \"source\": null, \"keywords\": []}]}");
    }

    @Test
    void get_withoutCv_returnsNoFindings() {
        given(checks.fit("vacancy-1")).willReturn(new CvFit(false, List.of()));

        assertThat(mvc.get().uri("/api/vacancies/vacancy-1/cv-fit"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("{\"cv\": false, \"findings\": []}");
    }

    @Test
    void get_unknownVacancy_returnsNotFound() {
        given(checks.fit("vacancy-9")).willThrow(new UnknownVacancyException("vacancy-9"));

        ProblemAssert.assertThat(mvc.get().uri("/api/vacancies/vacancy-9/cv-fit"))
                .isProblem(HttpStatus.NOT_FOUND, "No vacancy vacancy-9");
    }
}
