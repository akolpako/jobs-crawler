package io.github.akolpako.jobscrawler.adapter.out.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.json.JsonMapper;

/**
 * What every client of a provider does, checked on invented answers in the shape of the provider's documentation,
 * without network. The test of each client extends it and says how its provider answers; its own tests then cover
 * the headers, the body and what else is particular to the provider.
 */
public abstract class ProviderClientContract {

    /** The key every request is sent with. */
    protected static final ProviderAccess KEY = ProviderAccess.of(new ApiKey(ModelKeyFixture.KEY));

    private static final String SECRET_PART = "0000000000000000";

    protected static final JsonMapper JSON = JsonMapper.builder().build();

    /** The client under test, bound to the stubbed provider and to {@link #waits()}. */
    protected abstract ProviderClient client();

    /** The same client asking every {@code poll} of a pause whether the call was given up. */
    protected abstract ProviderClient polling(Duration poll);

    /** A client of the provider at {@code address} over a real connection, which asks quickly for {@code quick}. */
    protected abstract ProviderClient quickAt(URI address, Duration quick);

    /** The pauses the client asked for between attempts, in their order. */
    protected abstract List<Duration> waits();

    /** Why the provider ends an answer that calls the tool, in its words. */
    protected abstract String stopReasonOfCall();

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

    /** The provider refuses the next request for its limit of requests and says how many seconds to wait. */
    protected abstract void givenLimitOfRequests(String retryAfter);

    /** The next {@code times} requests get no answer at all. */
    protected abstract void givenNoAnswer(int times);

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

        assertThat(reply.stopReason()).isEqualTo(stopReasonOfCall());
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
        givenNoAnswer(1);
        givenToolCall("submit_filter");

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

    @Test
    void modelsQuickly_noAnswer_failsUnavailableAfterOneAttempt() {
        givenNoAnswer(1);

        assertThatThrownBy(() -> client().modelsQuickly(KEY))
                .isInstanceOfSatisfying(
                        ProviderException.class, e -> assertThat(e.failure()).isEqualTo(ProviderFailure.UNAVAILABLE));
    }

    @Nested
    class Waits {

        private static final Duration POLL = Duration.ofSeconds(1);

        @Test
        void pause_givenUpMidway_endsCancelledAfterStepOfPoll() {
            givenFailure(ProviderFailure.UNAVAILABLE, 1);
            ProviderRequest request = request("submit_filter", true).withCancel(this::givenUpAfterFirstStep);

            assertThatThrownBy(() -> polling(POLL).send(KEY, request))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.CANCELLED));
            assertThat(waits()).containsExactly(POLL);
        }

        @Test
        void pause_notGivenUp_sleepsWholeWaitInStepsOfPoll() {
            givenFailure(ProviderFailure.UNAVAILABLE, 1);
            givenToolCall("submit_filter");

            polling(POLL).send(KEY, request("submit_filter", true));

            assertThat(waits()).containsExactly(POLL, POLL);
        }

        @ParameterizedTest
        @EnumSource(
                value = ProviderFailure.class,
                names = {"RATE_LIMITED", "UNAVAILABLE"})
        void temporaryRefusal_waitsTwoFourEight(ProviderFailure failure) {
            givenFailure(failure, 4);

            assertThatThrownBy(() -> client().send(KEY, request("submit_filter", true)))
                    .isInstanceOf(ProviderException.class);

            assertThat(waits()).containsExactly(Duration.ofSeconds(2), Duration.ofSeconds(4), Duration.ofSeconds(8));
        }

        @Test
        void retryAfter_isWaitedAsAsked() {
            givenLimitOfRequests("7");
            givenToolCall("submit_filter");

            client().send(KEY, request("submit_filter", true));

            assertThat(waits()).containsExactly(Duration.ofSeconds(7));
        }

        @Test
        void retryAfter_longerThanMinute_isCappedAtMinute() {
            givenLimitOfRequests("3600");
            givenToolCall("submit_filter");

            client().send(KEY, request("submit_filter", true));

            assertThat(waits()).containsExactly(Duration.ofMinutes(1));
        }

        @Test
        void retryAfter_pastTheTimeOfTheCall_isNotWaited() {
            givenLimitOfRequests("7");
            ProviderRequest request = request("submit_filter", true).withTimeout(Duration.ofSeconds(7));

            assertThatThrownBy(() -> client().send(KEY, request))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.RATE_LIMITED));
            assertThat(waits()).isEmpty();
        }

        @Test
        void retryAfter_withinTheTimeOfTheCall_isWaited() {
            givenLimitOfRequests("7");
            givenToolCall("submit_filter");

            client().send(KEY, request("submit_filter", true).withTimeout(Duration.ofSeconds(8)));

            assertThat(waits()).containsExactly(Duration.ofSeconds(7));
        }

        @Test
        void noAnswerTwice_failsUnavailable() {
            givenNoAnswer(2);

            assertThatThrownBy(() -> client().send(KEY, request("submit_filter", true)))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.UNAVAILABLE));
        }

        private boolean givenUpAfterFirstStep() {
            return !waits().isEmpty();
        }
    }

    @Nested
    @Timeout(20)
    class SilentProvider {

        private final CountDownLatch over = new CountDownLatch(1);
        private HttpServer silent;

        @BeforeEach
        void listen() throws IOException {
            silent = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            silent.start();
        }

        @AfterEach
        void stop() {
            over.countDown();
            silent.stop(0);
        }

        @Test
        void modelsQuickly_noHeaders_failsUnavailable() {
            silent.createContext("/", this::hang);

            assertThatThrownBy(() -> impatient().modelsQuickly(KEY))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.UNAVAILABLE));
        }

        @Test
        void modelsQuickly_bodyStalls_failsUnavailable() {
            silent.createContext("/", this::sendHeadersAndHang);

            assertThatThrownBy(() -> impatient().modelsQuickly(KEY))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.UNAVAILABLE));
        }

        @Test
        void send_noAnswerInTheTimeOfTheCall_failsUnavailable() {
            silent.createContext("/", this::hang);
            ProviderRequest request = request("submit_filter", true).withTimeout(Duration.ofMillis(300));

            assertThatThrownBy(() -> impatient().send(KEY, request))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.UNAVAILABLE));
        }

        @Test
        void send_bodyStallsPastTheTimeOfTheCall_failsUnavailable() {
            silent.createContext("/", this::sendHeadersAndHang);
            ProviderRequest request = request("submit_filter", true).withTimeout(Duration.ofMillis(300));

            assertThatThrownBy(() -> impatient().send(KEY, request))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.UNAVAILABLE));
        }

        private ProviderClient impatient() {
            URI address = URI.create("http://127.0.0.1:" + silent.getAddress().getPort());
            return quickAt(address, Duration.ofMillis(300));
        }

        private void sendHeadersAndHang(HttpExchange exchange) throws IOException {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, 0);
            exchange.getResponseBody().write('{');
            exchange.getResponseBody().flush();
            hang(exchange);
        }

        private void hang(HttpExchange exchange) {
            try {
                over.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        }
    }

    @Nested
    @ExtendWith(OutputCaptureExtension.class)
    class KeyStaysSecret {

        private final Logger web = (Logger) LoggerFactory.getLogger("org.springframework.web.client");
        private final Logger adapter =
                (Logger) LoggerFactory.getLogger("io.github.akolpako.jobscrawler.adapter.out.model");
        private Level webBefore;
        private Level adapterBefore;

        @BeforeEach
        void debug() {
            webBefore = web.getLevel();
            adapterBefore = adapter.getLevel();
            web.setLevel(Level.DEBUG);
            adapter.setLevel(Level.DEBUG);
        }

        @AfterEach
        void restore() {
            web.setLevel(webBefore);
            adapter.setLevel(adapterBefore);
        }

        @Test
        void sendAndRetries_logNoPartOfKey(CapturedOutput output) {
            givenFailure(ProviderFailure.UNAVAILABLE, 1);
            givenNoAnswer(1);
            givenToolCall("submit_filter");
            givenModelsOverTwoPages();

            client().send(KEY, request("submit_filter", true));
            client().models(KEY);

            assertThat(output).contains("trying again").doesNotContain(SECRET_PART);
        }

        @Test
        void sendAndRetries_logNoBody(CapturedOutput output) {
            givenFailure(ProviderFailure.UNAVAILABLE, 1);
            givenToolCall("submit_filter");

            client().send(KEY, request("submit_filter", true));

            assertThat(output).contains("trying again").doesNotContain("Judge the batch.", "verdicts");
        }

        @ParameterizedTest
        @EnumSource(
                value = ProviderFailure.class,
                mode = EnumSource.Mode.EXCLUDE,
                names = {"CANCELLED", "WEB_SEARCH_UNAVAILABLE"})
        void failure_namesNoPartOfKey(ProviderFailure failure, CapturedOutput output) {
            givenFailure(
                    failure, failure == ProviderFailure.RATE_LIMITED || failure == ProviderFailure.UNAVAILABLE ? 4 : 1);

            assertThatThrownBy(() -> client().send(KEY, request("submit_filter", true)))
                    .isInstanceOf(ProviderException.class)
                    .satisfies(e -> assertThat(stackOf(e)).doesNotContain(SECRET_PART));
            assertThat(output).doesNotContain(SECRET_PART);
        }

        @Test
        void noAnswer_namesNoPartOfKey() {
            givenNoAnswer(2);

            assertThatThrownBy(() -> client().send(KEY, request("submit_filter", true)))
                    .isInstanceOf(ProviderException.class)
                    .satisfies(e -> assertThat(stackOf(e)).doesNotContain(SECRET_PART));
        }
    }

    private static String stackOf(Throwable e) {
        StringWriter text = new StringWriter();
        e.printStackTrace(new PrintWriter(text));
        return text.toString();
    }
}
