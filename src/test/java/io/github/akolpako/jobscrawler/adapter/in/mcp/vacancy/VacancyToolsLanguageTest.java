package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpCalls;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpSliceTest;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolCallAssert;
import io.github.akolpako.jobscrawler.application.port.in.config.MainLanguageQuery;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.DecideUseCase;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyRefusal;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@McpSliceTest
class VacancyToolsLanguageTest {

    private static final Map<String, Object> THIRTY_ONE_GAPS = Map.of(
            "method",
            "keywords",
            "file",
            "/cv/CV.pdf",
            "gaps",
            IntStream.rangeClosed(1, 31).mapToObj(i -> "word" + i).toList());

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private DecideUseCase decide;

    @MockitoBean
    private MainLanguageQuery language;

    private McpCalls mcp;

    @BeforeEach
    void setUp() {
        mcp = new McpCalls(mvc);
    }

    static Stream<Arguments> gapsRefusals() {
        return Stream.of(
                Arguments.of(MainLanguage.EN, "cvCheck.gaps holds 31 words, at most 30"),
                Arguments.of(MainLanguage.RU, "Слов в cvCheck.gaps: 31, допустимо не больше 30"),
                Arguments.of(MainLanguage.DE, "cvCheck.gaps enthält 31 Wörter, höchstens 30"));
    }

    @ParameterizedTest
    @MethodSource("gapsRefusals")
    void setPreparation_tooManyGaps_answersInTheMainLanguage(MainLanguage main, String message) {
        given(language.mainLanguage()).willReturn(main);

        ToolCallAssert.assertThat(setPreparation(THIRTY_ONE_GAPS)).isError(message);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void setStatus_refusedInRussian_logsItInEnglish(CapturedOutput output) {
        given(language.mainLanguage()).willReturn(MainLanguage.RU);
        given(decide.decide(any(), any(), any()))
                .willThrow(new IllegalTransitionException(VacancyRefusal.NOT_LINKED.with("v1")));

        ToolCallAssert.assertThat(mcp.call("vacancy_set_status", Map.of("id", "v1", "status", "shortlisted")))
                .isError("Вакансия v1 не связана с дублем");
        assertThat(output.getOut()).contains("Tool vacancy_set_status refused").contains("Vacancy v1 is not linked");
    }

    @Test
    void setStatus_refusalWithoutKey_answersItAsItIs() {
        given(language.mainLanguage()).willReturn(MainLanguage.RU);
        given(decide.decide(any(), any(), any())).willThrow(new IllegalTransitionException("Vacancy v1 is FETCHED"));

        ToolCallAssert.assertThat(mcp.call("vacancy_set_status", Map.of("id", "v1", "status", "shortlisted")))
                .isError("Vacancy v1 is FETCHED");
    }

    @Test
    void setStatus_useCaseFails_answersInEnglish() {
        given(language.mainLanguage()).willReturn(MainLanguage.RU);
        given(decide.decide(any(), any(), any())).willThrow(new IllegalStateException("boom"));

        ToolCallAssert.assertThat(mcp.call("vacancy_set_status", Map.of("id", "v1", "status", "shortlisted")))
                .isError("Internal error, see the server log");
    }

    private McpCalls.ToolCall setPreparation(Map<String, Object> check) {
        return mcp.call(
                "vacancy_set_preparation",
                Map.of(
                        "id",
                        "v1",
                        "status",
                        "preparing",
                        "files",
                        List.of(Map.of("kind", "cv", "path", "/cv/CV.pdf")),
                        "cvCheck",
                        check));
    }
}
