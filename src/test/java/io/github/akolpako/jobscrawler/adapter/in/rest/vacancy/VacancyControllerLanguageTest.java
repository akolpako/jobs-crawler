package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.application.port.in.config.MainLanguageQuery;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.MergeDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.LocateVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.DecideUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.QueryVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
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
import org.springframework.http.MediaType;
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
    void watch_writeLostInRussian_answersConflictInRussian() {
        given(language.mainLanguage()).willReturn(MainLanguage.RU);
        given(decide.watch("v1", true))
                .willThrow(new ConcurrentUpdateException(StoreRefusal.VACANCY_CHANGED.with("v1")));

        ProblemAssert.assertThat(mvc.put().uri("/api/vacancies/v1/watch"))
                .isProblem(HttpStatus.CONFLICT, "Вакансия v1 изменилась после чтения или удалена");
    }

    @Test
    void watch_unknownVacancyInRussian_answersNotFoundInRussian() {
        given(language.mainLanguage()).willReturn(MainLanguage.RU);
        given(decide.watch("v9", true)).willThrow(new UnknownVacancyException("v9"));

        ProblemAssert.assertThat(mvc.put().uri("/api/vacancies/v9/watch"))
                .isProblem(HttpStatus.NOT_FOUND, "Нет вакансии v9");
    }

    @Test
    void setStatus_rejectionWithoutReasonInRussian_answersBadRequestInRussian() {
        given(language.mainLanguage()).willReturn(MainLanguage.RU);

        ProblemAssert.assertThat(mvc.patch()
                        .uri("/api/vacancies/v1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"rejected\"}"))
                .isProblem(HttpStatus.BAD_REQUEST, "Для отказа нужна причина");
    }

    @Test
    void setStatus_unknownStatusInRussian_answersBadRequestInRussian() {
        given(language.mainLanguage()).willReturn(MainLanguage.RU);

        ProblemAssert.assertThat(mvc.patch()
                        .uri("/api/vacancies/v1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"maybe\"}"))
                .isProblem(HttpStatus.BAD_REQUEST, "Неизвестное значение status: «maybe»");
    }

    @Test
    void watch_useCaseFails_answersInEnglish() {
        given(language.mainLanguage()).willReturn(MainLanguage.RU);
        given(decide.watch("v1", true)).willThrow(new IllegalStateException("boom"));

        ProblemAssert.assertThat(mvc.put().uri("/api/vacancies/v1/watch"))
                .isProblem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal error, see the server log");
    }
}
