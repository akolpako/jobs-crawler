package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.application.port.in.config.MainLanguageQuery;
import io.github.akolpako.jobscrawler.application.port.in.place.ManagePlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.QueryPlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.SearchPlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.TownFilesUseCase;
import io.github.akolpako.jobscrawler.domain.place.PlaceHolds;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(PlaceController.class)
class PlaceControllerLanguageTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private QueryPlacesUseCase query;

    @MockitoBean
    private ManagePlacesUseCase manage;

    @MockitoBean
    private SearchPlacesUseCase search;

    @MockitoBean
    private TownFilesUseCase towns;

    @MockitoBean
    private MainLanguageQuery language;

    @Test
    void delete_heldPlace_answersConflictInRussian() {
        given(language.mainLanguage()).willReturn(MainLanguage.RU);
        willThrow(new IllegalTransitionException(
                        new PlaceHolds(true, true, false, List.of("LinkedIn")).refusal("Zürich")))
                .given(manage)
                .delete("place-1", 0L);

        ProblemAssert.assertThat(mvc.delete().uri("/api/places/place-1?version=0"))
                .isProblem(
                        HttpStatus.CONFLICT,
                        "Zürich нельзя удалить: есть вакансии и написания, и его использует локация LinkedIn.");
    }
}
