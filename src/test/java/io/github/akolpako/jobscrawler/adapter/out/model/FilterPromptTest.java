package io.github.akolpako.jobscrawler.adapter.out.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingBatch;
import io.github.akolpako.jobscrawler.domain.fixture.Journey;
import io.github.akolpako.jobscrawler.domain.fixture.LocatedVacanciesFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class FilterPromptTest {

    @Test
    void batch_vacancyWithSalary_givesItsCurrency() {
        Batch batch = new Batch(
                "b1",
                EvaluationStage.FILTER,
                Instant.parse("2026-12-05T10:30:00Z"),
                Journey.CRITERIA,
                List.of(VacancyFixture.create()
                        .withAttrs(new Attrs(24000, null, "EUR", null, null, null))
                        .fetched()
                        .build()),
                List.of(),
                new SpellingBatch(List.of(), List.of()),
                Map.of());

        assertThat(FilterPrompt.batch(batch, JsonMapper.builder().build()))
                .contains("\"attrs\":{\"salaryFrom\":24000,\"salaryTo\":null,\"currency\":\"EUR\",");
    }

    @Test
    void batch_vacancyCities_carryTheRecognisedPlaces() {
        Batch batch = new Batch(
                "b1",
                EvaluationStage.FILTER,
                Instant.parse("2026-12-05T10:30:00Z"),
                Journey.CRITERIA,
                LocatedVacanciesFixture.vacancies(),
                List.of(),
                new SpellingBatch(List.of(), List.of()),
                LocatedVacanciesFixture.located());

        String sent = FilterPrompt.batch(batch, JsonMapper.builder().build());

        assertThat(sent).contains("""
                        "city":"Köniz","places":[{"country":"CH","region":"CH-BE","city":"Köniz"}],"postedAt":""", """
                        "city":"Remote","remote":true,"postedAt":""", """
                        "city":"Atlantis","postedAt":""");
        assertThat(sent).contains("v-no-place").doesNotContain("Opportunity", "opportunity");
    }
}
