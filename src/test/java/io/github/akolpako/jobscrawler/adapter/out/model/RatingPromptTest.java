package io.github.akolpako.jobscrawler.adapter.out.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingBatch;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingCall;
import io.github.akolpako.jobscrawler.domain.fixture.Journey;
import io.github.akolpako.jobscrawler.domain.fixture.LocatedVacanciesFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class RatingPromptTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void batch_vacancyWithSalary_givesItsCurrency() {
        RatingCall call = new RatingCall(
                new ModelTarget(
                        ProviderKind.ANTHROPIC,
                        ModelKeyFixture.create().build().access(),
                        ModelTableFixture.SONNET,
                        false),
                "Rate.",
                MainLanguage.EN,
                new Batch(
                        "b1",
                        EvaluationStage.RATING,
                        Instant.parse("2026-12-05T10:30:00Z"),
                        Journey.CRITERIA,
                        List.of(VacancyFixture.create()
                                .withAttrs(new Attrs(24000, 30000, "EUR", null, null, null))
                                .fetched()
                                .build()),
                        List.of(),
                        new SpellingBatch(List.of(), List.of()),
                        Map.of()),
                LocalDate.of(2026, 12, 5),
                List.of(),
                List.of());

        assertThat(RatingPrompt.batch(call, JSON))
                .contains("\"attrs\":{\"salaryFrom\":24000,\"salaryTo\":30000,\"currency\":\"EUR\",");
    }

    @Test
    void batch_vacancyCities_carryTheRecognisedPlaces() {
        RatingCall call = new RatingCall(
                new ModelTarget(
                        ProviderKind.ANTHROPIC,
                        ModelKeyFixture.create().build().access(),
                        ModelTableFixture.SONNET,
                        false),
                "Rate.",
                MainLanguage.EN,
                new Batch(
                        "b1",
                        EvaluationStage.RATING,
                        Instant.parse("2026-12-05T10:30:00Z"),
                        Journey.CRITERIA,
                        LocatedVacanciesFixture.vacancies(),
                        List.of(),
                        new SpellingBatch(List.of(), List.of()),
                        LocatedVacanciesFixture.located()),
                LocalDate.of(2026, 12, 5),
                List.of(),
                List.of());

        String sent = RatingPrompt.batch(call, JSON);

        assertThat(sent).contains("""
                        "city":"Köniz","places":[{"country":"CH","region":"CH-BE","city":"Köniz"}],"postedAt":""", """
                        "city":"Remote","remote":true,"postedAt":""", """
                        "city":"Atlantis","postedAt":""");
        assertThat(sent).contains("v-no-place").doesNotContain("Opportunity", "opportunity");
    }
}
