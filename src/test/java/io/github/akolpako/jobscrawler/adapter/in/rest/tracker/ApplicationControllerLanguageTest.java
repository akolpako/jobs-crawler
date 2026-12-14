package io.github.akolpako.jobscrawler.adapter.in.rest.tracker;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.port.in.config.MainLanguageQuery;
import io.github.akolpako.jobscrawler.application.port.in.tracker.TrackApplicationsUseCase;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatusName;
import io.github.akolpako.jobscrawler.domain.tracker.TrackerRefusal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@RestSliceTest
class ApplicationControllerLanguageTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private TrackApplicationsUseCase applications;

    @Autowired
    private MainLanguageQuery language;

    @Test
    void update_statusCannotChange_answersConflictInRussian() {
        given(language.mainLanguage()).willReturn(MainLanguage.RU);
        given(applications.update(eq("a1"), any(), eq(3L)))
                .willThrow(new IllegalTransitionException(TrackerRefusal.TRANSITION.with(
                        "a1",
                        ApplicationStatusName.of(ApplicationStatus.OFFER),
                        ApplicationStatusName.of(ApplicationStatus.INTERVIEW))));

        ProblemAssert.assertThat(mvc.patch()
                        .uri("/api/applications/a1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\": 3, \"salary\": \"100k\"}"))
                .isProblem(HttpStatus.CONFLICT, "Отклик «a1» в статусе Оффер: перейти в статус Собеседование нельзя");
    }
}
