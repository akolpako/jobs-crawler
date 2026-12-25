package io.github.akolpako.jobscrawler.adapter.out.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.domain.fixture.Journey;
import io.github.akolpako.jobscrawler.domain.fixture.LocatedVacanciesFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CardPromptTest {

    @Test
    void cards_vacancyCities_carryTheRecognisedPlaces() {
        CardCall call = new CardCall(
                new ModelTarget(
                        ProviderKind.ANTHROPIC,
                        ModelKeyFixture.create().build().access(),
                        ModelTableFixture.HAIKU,
                        true),
                "Judge the cards.",
                MainLanguage.EN,
                Journey.CRITERIA,
                LocatedVacanciesFixture.vacancies(),
                LocatedVacanciesFixture.located(),
                List.of(),
                Duration.ofSeconds(60));

        String sent = CardPrompt.cards(call, JsonMapper.builder().build());

        assertThat(sent).contains("""
                        "city":"Köniz","places":[{"country":"CH","region":"CH-BE","city":"Köniz"}],"postedAt":""", """
                        "city":"Remote","remote":true,"postedAt":""", """
                        "city":"Atlantis","postedAt":""");
        assertThat(sent).contains("v-no-place").doesNotContain("Opportunity", "opportunity");
    }
}
