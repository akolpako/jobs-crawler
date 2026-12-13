package io.github.akolpako.jobscrawler.application.vacancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.application.fake.FakeCriteriaRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.EvaluationWords;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyFinder;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySearch;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySummary;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class VacancyQueryServiceTest {

    private static final Paging FIRST_PAGE = new Paging(0, 20);
    private static final Instant NOW = Instant.parse("2026-11-30T08:00:00Z");
    private static final Instant CREATED_AT = Instant.parse("2026-11-01T08:00:00Z");
    private static final Rating JAVA_AND_COMMUTE =
            Rating.scored(List.of(2), List.of(3), "Java team.", new Score(2, 63));

    private final VacancyFinder finder = mock(VacancyFinder.class);
    private final FakeCriteriaRepository criteria = new FakeCriteriaRepository();
    private final VacancyQueryService service = new VacancyQueryService(
            finder,
            new FakeVacancyRepository(),
            criteria,
            new PipelineClock(new FakeSettingsRepository(), Clock.fixed(NOW, ZoneOffset.UTC)));

    private static VacancySummary listed(String id, @Nullable Rating rating, @Nullable Integer criteriaVersion) {
        return marked(id, rating, criteriaVersion);
    }

    private static VacancySummary marked(
            String id, @Nullable Rating rating, @Nullable Integer criteriaVersion, Mark... marks) {
        return new VacancySummary(
                id,
                "Example AG",
                "company-1",
                "Java Engineer",
                "Bern",
                List.of(),
                VacancyStatus.PREPARED,
                List.of(),
                Attrs.NONE,
                null,
                rating,
                criteriaVersion,
                List.of(),
                List.of(marks),
                List.of("quote_not_found"),
                null,
                false,
                null,
                null);
    }

    @Test
    void search_byGroup_asksTheFinder() {
        VacancySearch search =
                new VacancySearch(Set.of(), null, null, null, VacancySearch.WATCH_GROUP, null, null, null, false);

        service.search(search, FIRST_PAGE);

        verify(finder).search(search, FIRST_PAGE);
    }

    @Test
    void closedInPreparation_asksForTheLast30Days() {
        service.closedInPreparation(FIRST_PAGE);

        verify(finder).closedInPreparationSince(Instant.parse("2026-10-31T08:00:00Z"), FIRST_PAGE);
    }

    @Test
    void wordsOf_ratedVacancies_explainEachByItsCriteriaVersion() {
        criteria.insert(
                new CriteriaVersion(1, CREATED_AT, CriteriaFixture.create().build()));
        criteria.insert(new CriteriaVersion(
                2,
                CREATED_AT,
                CriteriaFixture.create()
                        .withPlus(new Rule(2, "Kotlin and Java", 4))
                        .build()));

        Map<String, EvaluationWords> words =
                service.wordsOf(List.of(listed("v1", JAVA_AND_COMMUTE, 1), listed("v2", JAVA_AND_COMMUTE, 2)));

        assertThat(words.values())
                .extracting(EvaluationWords::breakdown)
                .containsExactlyInAnyOrder(
                        "+3 Java, Spring, Kafka, -1 Commute = 2, 63/100", "+4 Kotlin and Java, -1 Commute = 2, 63/100");
        assertThat(words.get("v2").plus()).containsExactly(new Rule(2, "Kotlin and Java", 4));
        assertThat(words.get("v2").minus())
                .containsExactly(new Rule(3, "Commute: 3 office days outside the home city", -1));
    }

    @Test
    void wordsOf_marks_readAsTheAgentsWordsOrTheNameOfTheHardRule() {
        criteria.insert(
                new CriteriaVersion(1, CREATED_AT, CriteriaFixture.create().build()));

        Map<String, EvaluationWords> words = service.wordsOf(
                List.of(marked("v1", null, 1, new Mark("office", null), new Mark("other", "Team size"))));

        assertThat(words.get("v1"))
                .isEqualTo(new EvaluationWords(List.of(), List.of(), List.of("Office", "Team size"), null));
    }

    @Test
    void wordsOf_versionGone_namesTheNumbersWithoutWeightsAndTheMarksByKey() {
        Map<String, EvaluationWords> words =
                service.wordsOf(List.of(marked("v1", JAVA_AND_COMMUTE, 7, new Mark("office", null))));

        assertThat(words.get("v1"))
                .isEqualTo(new EvaluationWords(
                        List.of(new Rule(2, "Plus 2", 0)),
                        List.of(new Rule(3, "Minus 3", 0)),
                        List.of("office"),
                        "0 Plus 2, 0 Minus 3 = 2, 63/100"));
    }

    @Test
    void wordsOf_withoutScore_hasNoBreakdown() {
        Rating legacy = new Rating("green", List.of(2), List.of(), "Java team.", null);

        Map<String, EvaluationWords> words =
                service.wordsOf(List.of(listed("v1", null, null), listed("v2", legacy, 1)));

        assertThat(words.values()).extracting(EvaluationWords::breakdown).containsExactly(null, null);
    }
}
