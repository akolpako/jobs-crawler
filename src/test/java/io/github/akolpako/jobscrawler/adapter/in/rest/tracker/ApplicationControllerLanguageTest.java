package io.github.akolpako.jobscrawler.adapter.in.rest.tracker;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.application.port.in.config.MainLanguageQuery;
import io.github.akolpako.jobscrawler.application.port.in.tracker.TrackApplicationsUseCase;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.tracker.TrackerRefusal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(ApplicationController.class)
@Import(ApplicationControllerTest.FixedCalendarConfiguration.class)
class ApplicationControllerLanguageTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private TrackApplicationsUseCase applications;

    @MockitoBean
    private MainLanguageQuery language;

    @Test
    void update_statusCannotChange_answersConflictInRussian() {
        given(language.mainLanguage()).willReturn(MainLanguage.RU);
        given(applications.update(eq("a1"), any(), eq(3L)))
                .willThrow(new IllegalTransitionException(TrackerRefusal.TRANSITION.with("a1", "offer", "interview")));

        ProblemAssert.assertThat(mvc.patch()
                        .uri("/api/applications/a1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\": 3, \"salary\": \"100k\"}"))
                .isProblem(HttpStatus.CONFLICT, "Отклик «a1» в статусе offer и не может перейти в interview");
    }
}
