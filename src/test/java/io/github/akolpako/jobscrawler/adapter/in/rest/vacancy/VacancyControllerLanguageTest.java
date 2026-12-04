package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.application.port.in.config.MainLanguageQuery;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.MergeDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.LocateVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.DecideUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.QueryVacanciesUseCase;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.shared.SharedRefusal;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyRefusal;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(VacancyController.class)
class VacancyControllerLanguageTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private QueryVacanciesUseCase vacancies;

    @MockitoBean
    private DecideUseCase decide;

    @MockitoBean
    private MergeDuplicatesUseCase duplicates;

    @MockitoBean
    private LocateVacanciesUseCase places;

    @MockitoBean
    private MainLanguageQuery language;

    static Stream<Arguments> transitionRefusals() {
        return Stream.of(
                Arguments.of(MainLanguage.EN, "Vacancy v1 is SHORTLISTED, expected [NEW]"),
                Arguments.of(MainLanguage.RU, "Вакансия v1 в статусе SHORTLISTED, ожидался один из [NEW]"),
                Arguments.of(MainLanguage.DE, "Stelle v1 ist SHORTLISTED, erwartet [NEW]"));
    }

    static Stream<Arguments> valueRefusals() {
        return Stream.of(
                Arguments.of(MainLanguage.EN, "text must not be blank"),
                Arguments.of(MainLanguage.RU, "Поле text не может быть пустым"),
                Arguments.of(MainLanguage.DE, "text darf nicht leer sein"));
    }

    @ParameterizedTest
    @MethodSource("transitionRefusals")
    void watch_notNew_answersConflictInTheMainLanguage(MainLanguage main, String detail) {
        given(language.mainLanguage()).willReturn(main);
        given(decide.watch("v1", true))
                .willThrow(new IllegalTransitionException(
                        VacancyRefusal.UNEXPECTED_STATUS.with("v1", "SHORTLISTED", "[NEW]")));

        ProblemAssert.assertThat(mvc.put().uri("/api/vacancies/v1/watch")).isProblem(HttpStatus.CONFLICT, detail);
    }

    @ParameterizedTest
    @MethodSource("valueRefusals")
    void watch_invalidValue_answersBadRequestInTheMainLanguage(MainLanguage main, String detail) {
        given(language.mainLanguage()).willReturn(main);
        given(decide.watch("v1", true)).willThrow(new InvalidValueException(SharedRefusal.BLANK.with("text")));

        ProblemAssert.assertThat(mvc.put().uri("/api/vacancies/v1/watch")).isProblem(HttpStatus.BAD_REQUEST, detail);
    }

    @Test
    void watch_refusalWithoutKey_answersItAsItIs() {
        given(language.mainLanguage()).willReturn(MainLanguage.RU);
        given(decide.watch("v1", true)).willThrow(new IllegalTransitionException("Vacancy v1 is SHORTLISTED"));

        ProblemAssert.assertThat(mvc.put().uri("/api/vacancies/v1/watch"))
                .isProblem(HttpStatus.CONFLICT, "Vacancy v1 is SHORTLISTED");
    }

    @Test
    void watch_useCaseFails_answersInEnglish() {
        given(language.mainLanguage()).willReturn(MainLanguage.RU);
        given(decide.watch("v1", true)).willThrow(new IllegalStateException("boom"));

        ProblemAssert.assertThat(mvc.put().uri("/api/vacancies/v1/watch"))
                .isProblem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal error, see the server log");
    }
}
