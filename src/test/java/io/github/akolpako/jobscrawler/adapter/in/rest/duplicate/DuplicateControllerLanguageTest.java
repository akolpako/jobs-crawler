package io.github.akolpako.jobscrawler.adapter.in.rest.duplicate;

import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.application.port.in.collect.RecheckDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.MainLanguageQuery;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.QueryDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.LocateVacanciesUseCase;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateRefusal;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(DuplicateController.class)
class DuplicateControllerLanguageTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private QueryDuplicatesUseCase duplicates;

    @MockitoBean
    private LocateVacanciesUseCase places;

    @MockitoBean
    private RecheckDuplicatesUseCase recheck;

    @MockitoBean
    private MainLanguageQuery language;

    @Test
    void compare_withItself_answersBadRequestInRussian() {
        given(language.mainLanguage()).willReturn(MainLanguage.RU);
        given(duplicates.compare("v1", "v1"))
                .willThrow(new InvalidValueException(DuplicateRefusal.SELF_COMPARE.with("v1")));

        ProblemAssert.assertThat(mvc.get().uri("/api/vacancies/v1/compare/v1"))
                .isProblem(HttpStatus.BAD_REQUEST, "Вакансию v1 сравнивают с другой вакансией, а не с ней самой");
    }
}
