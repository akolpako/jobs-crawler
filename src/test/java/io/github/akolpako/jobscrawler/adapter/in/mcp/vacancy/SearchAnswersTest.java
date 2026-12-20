package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySummary;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class SearchAnswersTest {

    private static final Instant BEFORE_THE_SEARCH = Instant.parse("2026-11-15T09:00:00.123456789Z");

    private final MutableClock clock = new MutableClock(BEFORE_THE_SEARCH);
    private final SearchAnswers answers =
            new SearchAnswers(() -> 0, () -> MainLanguage.EN, mock(QueryCompaniesUseCase.class), clock);

    @Test
    void answer_searchTakesTime_nowIsTheMillisecondBeforeIt() {
        SearchView view = answers.answer(this::slowSearch);

        assertThat(view.now()).isEqualTo(Instant.parse("2026-11-15T09:00:00.123Z"));
    }

    private ResultPage<VacancySummary> slowSearch() {
        clock.advance(Duration.ofSeconds(5));
        return new ResultPage<>(List.of(), new Paging(0, VacancyReadTools.PAGE_SIZE), 0);
    }
}
