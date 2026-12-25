package io.github.akolpako.jobscrawler.adapter.out.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardSubmission;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.InvalidPart;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.domain.evaluation.CardVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.fixture.Journey;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ModelEvaluationCardTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String GUIDE = "Judge the cards.";
    private static final Vacancy CARD = VacancyFixture.create()
            .withId("v1")
            .withRole("Frontend Developer")
            .withAttrs(new Attrs(null, null, null, "de: Fluent", null, null))
            .discovered()
            .build();
    private static final ModelTarget TARGET = new ModelTarget(
            ProviderKind.ANTHROPIC,
            ModelKeyFixture.create().build().access(),
            ModelTableFixture.HAIKU,
            Effort.LOW,
            true,
            false,
            CallCancel.NEVER);

    private final RecordingClient client = new RecordingClient();
    private final ModelEvaluation evaluation = new ModelEvaluation(new ProviderClients(List.of(client)), JSON);

    private static CardCall call(List<Vacancy> cards) {
        return new CardCall(
                TARGET, GUIDE, MainLanguage.DE, Journey.CRITERIA, cards, Map.of(), List.of(), Duration.ofSeconds(60));
    }

    private CardReply answering(@Nullable String toolInput) {
        client.answers(toolInput == null ? null : JSON.readTree(toolInput));
        return evaluation.screenCards(call(List.of(CARD)));
    }

    @Test
    void sendsGuideThenCachedCriteria() {
        evaluation.screenCards(call(List.of(CARD)));

        ProviderRequest request = client.request();
        assertThat(request.system()).extracting(SystemBlock::cached).containsExactly(false, true);
        assertThat(request.system().getFirst().text()).isEqualTo(GUIDE);
        assertThat(request.system().get(1).text())
                .startsWith("The criteria of the user, version 1:")
                .contains("\"key\":\"role\"")
                .doesNotContain("Lead, Staff or Principal scope");
    }

    @Test
    void sendsCardsWithoutText() {
        evaluation.screenCards(call(List.of(CARD)));

        String turn = client.request().turns().getFirst().text();
        assertThat(JSON.readTree(turn.substring(turn.indexOf('\n') + 1))).isEqualTo(JSON.readTree("""
                {"cards": [{"id": "v1", "role": "Frontend Developer", "company": "Example AG", "city": "Bern",
                  "postedAt": "2026-11-13",
                  "attrs": {"salaryFrom": null, "salaryTo": null, "currency": null, "language": "de: Fluent",
                    "workplace": null, "employmentType": null}}]}"""));
    }

    @Test
    void asksForStrictToolOfAnswer() {
        evaluation.screenCards(call(List.of(CARD)));

        ProviderRequest request = client.request();
        assertThat(request.tool().name()).isEqualTo("submit_card_check");
        assertThat(request.tool().forced()).isTrue();
        assertThat(request.tool().schema()).isEqualTo(Schemas.read("submit_card_check"));
        assertThat(request.webSearches()).isNull();
        assertThat(request.maxTokens()).isEqualTo(8_000);
    }

    @Test
    void reject_readsRulesWithQuotes() {
        CardReply reply = answering("""
                {"verdicts": [{"vacancyId": "v1", "role": "Frontend Developer", "verdict": "reject",
                  "rules": [{"criterion": "role", "quote": "Frontend Developer", "found": "Frontend-Rolle"}]}]}""");

        assertThat(reply)
                .isInstanceOfSatisfying(
                        CardReply.Answered.class,
                        answered -> assertThat(answered.verdicts())
                                .containsExactly(new CardSubmission(
                                        "v1",
                                        "Frontend Developer",
                                        new CardVerdict(
                                                CardVerdict.Answer.REJECT,
                                                List.of(new RuleBreach(
                                                        "role", "Frontend Developer", "Frontend-Rolle"))))));
    }

    @Test
    void reject_withoutRules_isLater() {
        CardReply reply = answering("""
                {"verdicts": [{"vacancyId": "v1", "role": "Frontend Developer", "verdict": "reject", "rules": []}]}""");

        assertThat(reply)
                .isInstanceOfSatisfying(
                        CardReply.Answered.class,
                        answered -> assertThat(answered.verdicts())
                                .containsExactly(new CardSubmission("v1", "Frontend Developer", CardVerdict.LATER)));
    }

    @Test
    void download_dropsRules() {
        CardReply reply = answering("""
                {"verdicts": [{"vacancyId": "v1", "role": "Frontend Developer", "verdict": "download",
                  "rules": [{"criterion": "role", "quote": "Frontend Developer"}]}]}""");

        assertThat(reply)
                .isInstanceOfSatisfying(
                        CardReply.Answered.class,
                        answered -> assertThat(answered.verdicts())
                                .containsExactly(new CardSubmission("v1", "Frontend Developer", CardVerdict.DOWNLOAD)));
    }

    @Test
    void unknownVerdict_failsOnlyItsCard() {
        CardReply reply = answering("""
                {"verdicts": [{"vacancyId": "v1", "role": "Frontend Developer", "verdict": "maybe"},
                              {"role": "Backend Engineer", "verdict": "later"}]}""");

        assertThat(reply).isInstanceOfSatisfying(CardReply.Answered.class, answered -> {
            assertThat(answered.verdicts()).isEmpty();
            assertThat(answered.invalid()).containsExactly(new InvalidPart("v1", "Vacancy v1: Unknown Answer maybe"));
            assertThat(answered.unnamed()).isOne();
        });
    }

    @Test
    void noToolCall_isMalformed() {
        assertThat(answering(null))
                .isInstanceOfSatisfying(
                        CardReply.Malformed.class,
                        malformed ->
                                assertThat(malformed.problem()).contains("without calling the tool submit_card_check"));
    }

    @Test
    void moreCardsThanOneCallTakes_isRefused() {
        List<Vacancy> cards = Collections.nCopies(CardCall.MAX_CARDS + 1, CARD);

        assertThatThrownBy(() -> call(cards)).isInstanceOf(IllegalArgumentException.class);
    }
}
