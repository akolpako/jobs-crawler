package io.github.akolpako.jobscrawler.adapter.out.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import tools.jackson.databind.json.JsonMapper;

/**
 * What every client of a provider does, checked on invented answers in the shape of the provider's documentation,
 * without network. The test of each client extends it and says how its provider answers; its own tests then cover
 * the headers, the body and what else is particular to the provider.
 */
public abstract class ProviderClientContract {

    /** The key every request is sent with. */
    protected static final ApiKey KEY = new ApiKey(ModelKeyFixture.KEY);

    protected static final JsonMapper JSON = JsonMapper.builder().build();

    /** The client under test, bound to the stubbed provider and to {@link #waits()}. */
    protected abstract ProviderClient client();

    /** The pauses the client asked for between attempts, in their order. */
    protected abstract List<Duration> waits();

    /** The provider lists its models over two pages; returns the ids it offers, retired ones left out. */
    protected abstract List<String> givenModelsOverTwoPages();

    /** The provider answers the next request with a call of {@code tool}; returns the usage of that answer. */
    protected abstract TokenUsage givenToolCall(String tool);

    /** The provider answers first without a call of the tool, then with the call of {@code tool}. */
    protected abstract void givenTextThenToolCall(String tool);

    /** The provider answers every request without a call of the tool. */
    protected abstract void givenOnlyText(int answers);

    /** The provider pauses the turn once, then answers with a call of {@code tool}. */
    protected abstract void givenPauseThenToolCall(String tool);

    /** The provider cuts the answer at the limit of tokens once, then answers with a call of {@code tool}. */
    protected abstract void givenCutThenToolCall(String tool);

    /**
     * The provider cuts the answer at the limit of tokens in the middle of the call of {@code tool} once, then
     * answers with the whole call.
     */
    protected abstract void givenCallCutThenToolCall(String tool);

    /** The provider cuts the answer in the middle of the call of {@code tool} twice. */
    protected abstract void givenCallCutTwice(String tool);

    /** The provider refuses the next {@code times} requests as it does for {@code failure}. */
    protected abstract void givenFailure(ProviderFailure failure, int times);

    /** The provider answers once without any answer at all, then with a call of {@code tool}. */
    protected abstract void givenNoAnswerThenToolCall(String tool);

    protected static ProviderRequest request(String tool, boolean forced) {
        return new ProviderRequest(
                "claude-haiku-5-5",
                Effort.LOW,
                List.of(new SystemBlock("Judge the batch.", true)),
                List.of(new ProviderTurn(ProviderTurn.Role.USER, "{\"vacancies\": []}")),
                new ReplyTool(tool, "Submit the verdicts", JSON.readTree("{\"type\": \"object\"}"), forced),
                null,
                4000,
                CallCancel.NEVER,
                null);
    }

    @Test
    void models_twoPages_returnsAllButRetired() {
        List<String> expected = givenModelsOverTwoPages();

        List<OfferedModel> models = client().models(KEY);

        assertThat(models).extracting(OfferedModel::id).containsExactlyElementsOf(expected);
    }

    @Test
    void send_forcedTool_returnsInputOfCall() {
        TokenUsage usage = givenToolCall("submit_filter");

        ProviderReply reply = client().send(KEY, request("submit_filter", true));

        assertThat(reply.answer().path("verdicts").path(0).path("verdict").stringValue())
                .isEqualTo("pass");
        assertThat(reply.usage()).isEqualTo(usage);
    }

    @Test
    void send_askedToolNotCalled_asksOnceAndReturnsCall() {
        givenTextThenToolCall("submit_filter");

        ProviderReply reply = client().send(KEY, request("submit_filter", false));

        assertThat(reply.toolInput()).isNotNull();
    }

    @Test
    void send_askedToolNeverCalled_givesMalformedReplyAfterOneRequest() {
        givenOnlyText(2);

        ProviderReply reply = client().send(KEY, request("submit_filter", false));

        assertThatThrownBy(reply::answer).isInstanceOf(MalformedReplyException.class);
    }

    @Test
    void send_forcedToolNotCalled_givesMalformedReplyWithoutAsking() {
        givenOnlyText(1);

        ProviderReply reply = client().send(KEY, request("submit_filter", true));

        assertThat(reply.toolInput()).isNull();
    }

    @Test
    void send_pausedTurn_continuesUntilCall() {
        givenPauseThenToolCall("save_brief");

        ProviderReply reply = client().send(KEY, request("save_brief", false));

        assertThat(reply.toolInput()).isNotNull();
    }

    @Test
    void send_cutAtLimit_triesOnceMore() {
        givenCutThenToolCall("submit_rating");

        ProviderReply reply = client().send(KEY, request("submit_rating", true));

        assertThat(reply.toolInput()).isNotNull();
    }

    @Test
    void send_callCutAtLimit_triesOnceMore() {
        givenCallCutThenToolCall("submit_filter");

        ProviderReply reply = client().send(KEY, request("submit_filter", true));

        assertThat(reply.stopReason()).isEqualTo("tool_use");
    }

    @Test
    void send_callCutTwice_givesNoCall() {
        givenCallCutTwice("submit_filter");

        ProviderReply reply = client().send(KEY, request("submit_filter", true));

        assertThat(reply.toolInput()).isNull();
    }

    @ParameterizedTest
    @EnumSource(
            value = ProviderFailure.class,
            names = {"KEY_REJECTED", "BILLING", "MODEL_UNAVAILABLE", "REJECTED_REQUEST", "TOO_LARGE"})
    void send_finalRefusal_failsWithoutRetry(ProviderFailure failure) {
        givenFailure(failure, 1);

        assertThatThrownBy(() -> client().send(KEY, request("submit_filter", true)))
                .isInstanceOfSatisfying(
                        ProviderException.class, e -> assertThat(e.failure()).isEqualTo(failure));
        assertThat(waits()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(
            value = ProviderFailure.class,
            names = {"RATE_LIMITED", "UNAVAILABLE"})
    void send_temporaryRefusal_triesFourTimesThenFails(ProviderFailure failure) {
        givenFailure(failure, 4);

        assertThatThrownBy(() -> client().send(KEY, request("submit_filter", true)))
                .isInstanceOfSatisfying(
                        ProviderException.class, e -> assertThat(e.failure()).isEqualTo(failure));
        assertThat(waits()).hasSize(3);
    }

    @Test
    void send_givenUpBeforePause_failsCancelledWithoutWaiting() {
        givenFailure(ProviderFailure.RATE_LIMITED, 1);
        ProviderRequest givenUp = request("submit_filter", true).withCancel(() -> true);

        assertThatThrownBy(() -> client().send(KEY, givenUp))
                .isInstanceOfSatisfying(
                        ProviderException.class, e -> assertThat(e.failure()).isEqualTo(ProviderFailure.CANCELLED));
        assertThat(waits()).isEmpty();
    }

    @Test
    void send_noAnswerOnce_triesAgain() {
        givenNoAnswerThenToolCall("submit_filter");

        ProviderReply reply = client().send(KEY, request("submit_filter", true));

        assertThat(reply.toolInput()).isNotNull();
    }

    @Test
    void modelsQuickly_twoPages_returnsAllButRetired() {
        List<String> expected = givenModelsOverTwoPages();

        List<OfferedModel> models = client().modelsQuickly(KEY);

        assertThat(models).extracting(OfferedModel::id).containsExactlyElementsOf(expected);
    }

    @ParameterizedTest
    @EnumSource(
            value = ProviderFailure.class,
            names = {"KEY_REJECTED", "RATE_LIMITED", "UNAVAILABLE"})
    void modelsQuickly_failure_isAskedOnce(ProviderFailure failure) {
        givenFailure(failure, 1);

        assertThatThrownBy(() -> client().modelsQuickly(KEY))
                .isInstanceOfSatisfying(
                        ProviderException.class, e -> assertThat(e.failure()).isEqualTo(failure));

        assertThat(waits()).isEmpty();
    }

    @Test
    void models_keyRejected_failsWithKeyRejected() {
        givenFailure(ProviderFailure.KEY_REJECTED, 1);

        assertThatThrownBy(() -> client().models(KEY))
                .isInstanceOfSatisfying(
                        ProviderException.class, e -> assertThat(e.failure()).isEqualTo(ProviderFailure.KEY_REJECTED));
    }
}
