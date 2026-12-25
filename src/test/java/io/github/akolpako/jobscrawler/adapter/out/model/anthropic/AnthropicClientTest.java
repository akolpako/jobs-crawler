package io.github.akolpako.jobscrawler.adapter.out.model.anthropic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderClient;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderClientContract;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderReply;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderRequest;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderTurn;
import io.github.akolpako.jobscrawler.adapter.out.model.ReplyTool;
import io.github.akolpako.jobscrawler.adapter.out.model.SystemBlock;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.slf4j.LoggerFactory;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

class AnthropicClientTest extends ProviderClientContract {

    private static final String API = "https://api.anthropic.com";
    private static final String MESSAGES = API + "/v1/messages";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-05T12:00:00Z"), ZoneOffset.UTC);
    private static final String SECRET_PART = "0000000000000000";
    private static final Map<ProviderFailure, Failing> FAILURES = Map.of(
            ProviderFailure.KEY_REJECTED, new Failing(401, "authentication-error"),
            ProviderFailure.BILLING, new Failing(402, "billing-error"),
            ProviderFailure.MODEL_UNAVAILABLE, new Failing(404, "not-found-error"),
            ProviderFailure.REJECTED_REQUEST, new Failing(400, "invalid-request-error"),
            ProviderFailure.TOO_LARGE, new Failing(413, "request-too-large"),
            ProviderFailure.RATE_LIMITED, new Failing(429, "rate-limit-error"),
            ProviderFailure.UNAVAILABLE, new Failing(529, "overloaded-error"));

    private final List<Duration> waits = new ArrayList<>();
    private final RestClient.Builder builder = RestClient.builder().baseUrl(API);
    private final MockRestServiceServer server =
            MockRestServiceServer.bindTo(builder).build();
    private final AnthropicClient client =
            new AnthropicClient(builder, JSON, waits::add, AnthropicHttp.MAX_RETRY_AFTER, CLOCK);

    @Override
    protected ProviderClient client() {
        return client;
    }

    @Override
    protected List<Duration> waits() {
        return waits;
    }

    @Override
    protected List<String> givenModelsOverTwoPages() {
        server.expect(requestTo(API + "/v1/models?limit=1000")).andRespond(json("models-page-1.json"));
        server.expect(requestTo(API + "/v1/models?limit=1000&after_id=claude-sonnet-5-5"))
                .andRespond(json("models-page-2.json"));
        return List.of("claude-haiku-5-5", "claude-sonnet-5-5", "claude-haiku-4-5-20251001");
    }

    @Override
    protected TokenUsage givenToolCall(String tool) {
        server.expect(requestTo(MESSAGES)).andRespond(toolCall(tool));
        return new TokenUsage(1200, 150, 3000, 0, 0);
    }

    @Override
    protected void givenTextThenToolCall(String tool) {
        server.expect(requestTo(MESSAGES)).andRespond(json("message-text.json"));
        server.expect(requestTo(MESSAGES))
                .andExpect(jsonPath("$.messages[1].role").value("assistant"))
                .andExpect(jsonPath("$.messages[2].content")
                        .value("Give your answer now by calling the tool " + tool + "."))
                .andRespond(toolCall(tool));
    }

    @Override
    protected void givenOnlyText(int answers) {
        server.expect(times(answers), requestTo(MESSAGES)).andRespond(json("message-text.json"));
    }

    @Override
    protected void givenPauseThenToolCall(String tool) {
        server.expect(requestTo(MESSAGES)).andRespond(json("message-pause.json"));
        server.expect(requestTo(MESSAGES))
                .andExpect(jsonPath("$.messages[1].content[1].type").value("web_search_tool_result"))
                .andRespond(toolCall(tool));
    }

    @Override
    protected void givenCutThenToolCall(String tool) {
        server.expect(requestTo(MESSAGES)).andRespond(json("message-max-tokens.json"));
        server.expect(requestTo(MESSAGES))
                .andExpect(jsonPath("$.max_tokens").value(8000))
                .andRespond(toolCall(tool));
    }

    @Override
    protected void givenCallCutThenToolCall(String tool) {
        server.expect(requestTo(MESSAGES)).andRespond(json("message-max-tokens-tool.json"));
        server.expect(requestTo(MESSAGES))
                .andExpect(jsonPath("$.max_tokens").value(8000))
                .andRespond(toolCall(tool));
    }

    @Override
    protected void givenCallCutTwice(String tool) {
        server.expect(times(2), requestTo(MESSAGES)).andRespond(json("message-max-tokens-tool.json"));
    }

    @Override
    protected void givenFailure(ProviderFailure failure, int times) {
        Failing failing = FAILURES.get(failure);
        server.expect(times(times), anything()).andRespond(error(failing.status(), failing.file()));
    }

    @Override
    protected void givenNoAnswerThenToolCall(String tool) {
        server.expect(requestTo(MESSAGES)).andRespond(withException(new SocketTimeoutException("Read timed out")));
        server.expect(requestTo(MESSAGES)).andRespond(toolCall(tool));
    }

    @AfterEach
    void allExpectedRequestsSent() {
        server.verify();
    }

    @Test
    void models_samePageAgain_failsUnavailable() {
        server.expect(requestTo(API + "/v1/models?limit=1000")).andRespond(json("models-page-1.json"));
        server.expect(requestTo(API + "/v1/models?limit=1000&after_id=claude-sonnet-5-5"))
                .andRespond(json("models-page-1.json"));

        assertThatThrownBy(() -> client.models(KEY))
                .isInstanceOfSatisfying(
                        ProviderException.class, e -> assertThat(e.failure()).isEqualTo(ProviderFailure.UNAVAILABLE));
    }

    @Test
    void models_pages_readsFieldsOfEachModel() {
        givenModelsOverTwoPages();

        List<OfferedModel> models = client.models(KEY);

        assertThat(models)
                .containsExactly(
                        OfferedModelFixture.create()
                                .withEfforts(Effort.LOW, Effort.MEDIUM, Effort.HIGH)
                                .build(),
                        OfferedModelFixture.of("claude-sonnet-5-5", "Claude Sonnet 5.5", "sonnet")
                                .withCreatedAt(Instant.parse("2026-09-15T00:00:00Z"))
                                .withWebSearch(null)
                                .build(),
                        OfferedModelFixture.of("claude-haiku-4-5-20251001", "Claude Haiku 4.5", "haiku")
                                .deprecated()
                                .withCreatedAt(Instant.parse("2025-10-01T00:00:00Z"))
                                .withWebSearch(false)
                                .build());
    }

    @Test
    void models_any_sendsKeyAndVersion() {
        server.expect(requestTo(API + "/v1/models?limit=1000"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("x-api-key", ModelKeyFixture.KEY))
                .andExpect(header("anthropic-version", "2023-06-01"))
                .andRespond(json("models-page-2.json"));

        assertThat(client.models(KEY)).hasSize(1);
    }

    @Nested
    class Quickly {

        @Test
        void modelsQuickly_noAnswer_failsUnavailableAfterOneAttempt() {
            server.expect(once(), anything()).andRespond(withException(new SocketTimeoutException("Read timed out")));

            assertThatThrownBy(() -> client.modelsQuickly(KEY))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.UNAVAILABLE));
        }

        @Test
        void modelsQuickly_firstPageTookTimeout_asksNoMorePages() {
            MutableClock clock = new MutableClock(CLOCK.instant());
            AnthropicClient slowly =
                    new AnthropicClient(builder, JSON, waits::add, AnthropicHttp.MAX_RETRY_AFTER, clock);
            server.expect(once(), requestTo(API + "/v1/models?limit=1000"))
                    .andRespond(after(clock, AnthropicProperties.QUICK, json("models-page-1.json")));

            assertThatThrownBy(() -> slowly.modelsQuickly(KEY))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.UNAVAILABLE));
        }

        private ResponseCreator after(MutableClock clock, Duration taken, ResponseCreator answer) {
            return request -> {
                clock.advance(taken);
                return answer.createResponse(request);
            };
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

        private AnthropicClient impatient() {
            URI address = URI.create("http://127.0.0.1:" + silent.getAddress().getPort());
            return new AnthropicClient(
                    RestClient.builder(),
                    HttpClientSettings.defaults(),
                    new AnthropicProperties(address, null, null, Duration.ofMillis(300)),
                    JSON,
                    CLOCK);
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
    class Body {

        @Test
        void send_forced_sendsHeadersSystemToolAndChoice() {
            server.expect(requestTo(MESSAGES))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(header("x-api-key", ModelKeyFixture.KEY))
                    .andExpect(header("anthropic-version", "2023-06-01"))
                    .andExpect(header("content-type", MediaType.APPLICATION_JSON_VALUE))
                    .andExpect(content().json("""
                            {"model": "claude-haiku-5-5", "max_tokens": 4000,
                             "system": [{"type": "text", "text": "Judge the batch.",
                                         "cache_control": {"type": "ephemeral"}}],
                             "messages": [{"role": "user", "content": "{\\"vacancies\\": []}"}],
                             "tools": [{"name": "submit_filter", "description": "Submit the verdicts", "strict": true,
                                        "input_schema": {"type": "object"}}],
                             "tool_choice": {"type": "tool", "name": "submit_filter"},
                             "output_config": {"effort": "low"}}""", true))
                    .andRespond(toolCall("submit_filter"));

            client.send(KEY, request("submit_filter", true));
        }

        @ParameterizedTest
        @EnumSource(Effort.class)
        void send_effort_namesItsLevel(Effort effort) {
            server.expect(requestTo(MESSAGES))
                    .andExpect(jsonPath("$.output_config.effort")
                            .value(effort.name().toLowerCase(Locale.ROOT)))
                    .andRespond(toolCall("submit_filter"));

            client.send(KEY, requestAt(effort, 4000));
        }

        @Test
        void send_modelWithoutLevels_leavesEffortOut() {
            server.expect(requestTo(MESSAGES))
                    .andExpect(jsonPath("$.output_config").doesNotExist())
                    .andRespond(toolCall("submit_filter"));

            client.send(KEY, requestAt(null, 4000));
        }

        @Test
        void send_notForced_sendsAutoChoice() {
            server.expect(requestTo(MESSAGES))
                    .andExpect(jsonPath("$.tool_choice.type").value("auto"))
                    .andExpect(jsonPath("$.tool_choice.name").doesNotExist())
                    .andRespond(toolCall("submit_filter"));

            client.send(KEY, request("submit_filter", false));
        }

        @Test
        void send_webSearch_addsServerToolWithMaxUses() {
            server.expect(requestTo(MESSAGES))
                    .andExpect(jsonPath("$.tools[1].type").value("web_search_20250305"))
                    .andExpect(jsonPath("$.tools[1].max_uses").value(3))
                    .andRespond(toolCall("save_brief"));

            client.send(KEY, briefRequest());
        }

        @Test
        void send_pausedTurn_sumsUsageOfBothCalls() {
            givenPauseThenToolCall("save_brief");

            ProviderReply reply = client.send(KEY, briefRequest());

            assertThat(reply.usage()).isEqualTo(new TokenUsage(6200, 210, 3000, 0, 2));
        }

        @Test
        void send_pausedTurnWithThinking_sendsWholeTurnBackUnchanged() {
            List<?> pausedTurn = JSON.convertValue(
                    JSON.readTree(read("message-pause-thinking.json")).path("content"), List.class);
            server.expect(requestTo(MESSAGES)).andRespond(json("message-pause-thinking.json"));
            server.expect(requestTo(MESSAGES))
                    .andExpect(jsonPath("$.messages[1].role").value("assistant"))
                    .andExpect(jsonPath("$.messages[1].content").value(pausedTurn))
                    .andRespond(toolCall("save_brief"));

            ProviderReply reply = client.send(KEY, briefRequest());

            assertThat(reply.toolInput()).isNotNull();
        }

        @Test
        void send_brief_sendsAutoChoiceBesideWebSearch() {
            server.expect(requestTo(MESSAGES))
                    .andExpect(jsonPath("$.tools[0].name").value("save_brief"))
                    .andExpect(jsonPath("$.tools[1].name").value("web_search"))
                    .andExpect(jsonPath("$.tool_choice.type").value("auto"))
                    .andRespond(toolCall("save_brief"));

            client.send(KEY, briefRequest());
        }

        @Test
        void send_searchFailedInsideAnswer_asksOnceForToolAndCountsSearch() {
            server.expect(requestTo(MESSAGES)).andRespond(json("message-search-error.json"));
            server.expect(requestTo(MESSAGES))
                    .andExpect(jsonPath("$.messages[1].content[1].content.type").value("web_search_tool_result_error"))
                    .andExpect(jsonPath("$.messages[2].content")
                            .value("Give your answer now by calling the tool save_brief."))
                    .andRespond(toolCall("save_brief"));

            ProviderReply reply = client.send(KEY, briefRequest());

            assertThat(reply.toolInput()).isNotNull();
            assertThat(reply.usage().webSearches()).isEqualTo(1);
        }

        @Test
        void send_pausedFourTimes_stopsAfterThreeContinuations() {
            server.expect(times(4), requestTo(MESSAGES)).andRespond(json("message-pause.json"));

            ProviderReply reply = client.send(KEY, briefRequest());

            assertThat(reply.stopReason()).isEqualTo("pause_turn");
        }

        @Test
        void send_schemaFailedOnce_repeatsSameRequestAndReturnsCall() {
            server.expect(requestTo(MESSAGES)).andRespond(json("message-schema-failed.json"));
            server.expect(requestTo(MESSAGES))
                    .andExpect(jsonPath("$.messages.length()").value(1))
                    .andExpect(jsonPath("$.max_tokens").value(4000))
                    .andRespond(toolCall("save_brief"));

            ProviderReply reply = client.send(KEY, briefRequest());

            assertThat(reply.stopReason()).isEqualTo("tool_use");
            assertThat(reply.usage()).isEqualTo(new TokenUsage(2200, 190, 3000, 0, 0));
        }

        @Test
        void send_schemaFailedTwice_givesNoCall() {
            server.expect(times(2), requestTo(MESSAGES)).andRespond(json("message-schema-failed.json"));

            ProviderReply reply = client.send(KEY, briefRequest());

            assertThat(reply.toolInput()).isNull();
            assertThat(reply.stopReason()).isEqualTo("schema_enforcement_failed");
        }

        @Test
        void send_cutTwice_givesCutAnswer() {
            server.expect(times(2), requestTo(MESSAGES)).andRespond(json("message-max-tokens.json"));

            ProviderReply reply = client.send(KEY, request("submit_filter", true));

            assertThat(reply.stopReason()).isEqualTo("max_tokens");
        }

        @Test
        void send_cutNearTheLongestAnswer_growsToItOnly() {
            server.expect(requestTo(MESSAGES)).andRespond(json("message-max-tokens.json"));
            server.expect(requestTo(MESSAGES))
                    .andExpect(jsonPath("$.max_tokens").value(128_000))
                    .andRespond(toolCall("submit_filter"));

            ProviderReply reply = client.send(KEY, requestAt(Effort.MAX, 100_000));

            assertThat(reply.stopReason()).isEqualTo("tool_use");
        }

        @Test
        void send_longestAnswerCut_isNotAskedAgain() {
            server.expect(once(), requestTo(MESSAGES)).andRespond(json("message-max-tokens.json"));

            ProviderReply reply = client.send(KEY, requestAt(Effort.MAX, 128_000));

            assertThat(reply.stopReason()).isEqualTo("max_tokens");
        }

        @Test
        void send_textBesideCall_keepsText() {
            givenToolCall("submit_filter");

            ProviderReply reply = client.send(KEY, request("submit_filter", true));

            assertThat(reply.text()).isEqualTo("Judging the batch.");
        }

        private ProviderRequest briefRequest() {
            return new ProviderRequest(
                    "claude-sonnet-5-5",
                    null,
                    List.of(new SystemBlock("Write a brief.", false)),
                    List.of(new ProviderTurn(ProviderTurn.Role.USER, "Example Systems AG")),
                    new ReplyTool("save_brief", "Save the brief", JSON.readTree("{\"type\": \"object\"}"), false),
                    3,
                    4000,
                    CallCancel.NEVER,
                    null);
        }
    }

    @Nested
    class Retries {

        private boolean givenUpAfterFirstStep() {
            return !waits.isEmpty();
        }

        @Test
        void pause_givenUpMidway_endsCancelledAfterStepOfPoll() {
            AnthropicClient polling = new AnthropicClient(builder, JSON, waits::add, AnthropicClient.POLL, CLOCK);
            server.expect(once(), requestTo(MESSAGES)).andRespond(error(529, "overloaded-error"));
            ProviderRequest request = request("submit_filter", true).withCancel(this::givenUpAfterFirstStep);

            assertThatThrownBy(() -> polling.send(KEY, request))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.CANCELLED));
            assertThat(waits).containsExactly(AnthropicClient.POLL);
        }

        @Test
        void pause_notGivenUp_sleepsWholeWaitInStepsOfPoll() {
            AnthropicClient polling = new AnthropicClient(builder, JSON, waits::add, AnthropicClient.POLL, CLOCK);
            server.expect(requestTo(MESSAGES)).andRespond(error(529, "overloaded-error"));
            givenToolCall("submit_filter");

            polling.send(KEY, request("submit_filter", true));

            assertThat(waits).containsExactly(Duration.ofSeconds(1), Duration.ofSeconds(1));
        }

        @Test
        void retryAfter_isWaitedAsAsked() {
            server.expect(requestTo(MESSAGES))
                    .andRespond(error(429, "rate-limit-error").header("retry-after", "7"));
            givenToolCall("submit_filter");

            client.send(KEY, request("submit_filter", true));

            assertThat(waits).containsExactly(Duration.ofSeconds(7));
        }

        @Test
        void retryAfter_longerThanMinute_isCappedAtMinute() {
            server.expect(requestTo(MESSAGES))
                    .andRespond(error(429, "rate-limit-error").header("retry-after", "3600"));
            givenToolCall("submit_filter");

            client.send(KEY, request("submit_filter", true));

            assertThat(waits).containsExactly(Duration.ofMinutes(1));
        }

        @Test
        void overloaded_waitsTwoFourEight() {
            givenFailure(ProviderFailure.UNAVAILABLE, 4);

            assertThatThrownBy(() -> client.send(KEY, request("submit_filter", true)))
                    .isInstanceOf(ProviderException.class);

            assertThat(waits).containsExactly(Duration.ofSeconds(2), Duration.ofSeconds(4), Duration.ofSeconds(8));
        }

        @Test
        void apiErrorWithShouldRetryFalse_failsAtOnce() {
            server.expect(once(), requestTo(MESSAGES))
                    .andRespond(error(500, "api-error").header("x-should-retry", "false"));

            assertThatThrownBy(() -> client.send(KEY, request("submit_filter", true)))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.UNAVAILABLE));
        }

        @Test
        void gatewayTimeout_isRetried() {
            server.expect(requestTo(MESSAGES)).andRespond(error(504, "timeout-error"));
            givenToolCall("submit_filter");

            client.send(KEY, request("submit_filter", true));

            assertThat(waits).containsExactly(Duration.ofSeconds(2));
        }

        @Test
        void retryAfter_pastTheTimeOfTheCall_isNotWaited() {
            server.expect(once(), requestTo(MESSAGES))
                    .andRespond(error(429, "rate-limit-error").header("retry-after", "7"));
            ProviderRequest request = request("submit_filter", true).withTimeout(Duration.ofSeconds(7));

            assertThatThrownBy(() -> client.send(KEY, request))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.RATE_LIMITED));
            assertThat(waits).isEmpty();
        }

        @Test
        void retryAfter_withinTheTimeOfTheCall_isWaited() {
            server.expect(requestTo(MESSAGES))
                    .andRespond(error(429, "rate-limit-error").header("retry-after", "7"));
            givenToolCall("submit_filter");

            client.send(KEY, request("submit_filter", true).withTimeout(Duration.ofSeconds(8)));

            assertThat(waits).containsExactly(Duration.ofSeconds(7));
        }

        @Test
        void noAnswerTwice_failsUnavailable() {
            server.expect(times(2), requestTo(MESSAGES))
                    .andRespond(withException(new SocketTimeoutException("Read timed out")));

            assertThatThrownBy(() -> client.send(KEY, request("submit_filter", true)))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.UNAVAILABLE));
        }

        @Test
        void rejectedRequest_namesProviderMessageAndRequestId() {
            givenFailure(ProviderFailure.REJECTED_REQUEST, 1);

            assertThatThrownBy(() -> client.send(KEY, request("submit_filter", true)))
                    .hasMessage(
                            "Anthropic answered /v1/messages with 400 invalid_request_error "
                                    + "(request-id req_011Exampleinvalidrequesterror): Example message of invalid_request_error");
        }

        @Test
        void requestIdHeader_winsOverBody() {
            server.expect(requestTo(MESSAGES))
                    .andRespond(error(401, "authentication-error").header("request-id", "req_011ExampleHeader"));

            assertThatThrownBy(() -> client.send(KEY, request("submit_filter", true)))
                    .hasMessage("Anthropic answered /v1/messages with 401 authentication_error "
                            + "(request-id req_011ExampleHeader)");
        }
    }

    @Nested
    @ExtendWith(OutputCaptureExtension.class)
    class PaidRepeats {

        @Test
        void send_cutAnswer_logsBothLimitsWithoutText(CapturedOutput output) {
            givenCutThenToolCall("submit_filter");

            client.send(KEY, request("submit_filter", true));

            assertThat(output)
                    .contains("Answer of claude-haiku-5-5 cut at 4000 tokens: asked again with 8000")
                    .doesNotContain("Judge the batch.");
        }

        @Test
        void send_schemaFailed_logsRepeat(CapturedOutput output) {
            server.expect(requestTo(MESSAGES)).andRespond(json("message-schema-failed.json"));
            server.expect(requestTo(MESSAGES)).andRespond(toolCall("submit_filter"));

            client.send(KEY, request("submit_filter", true));

            assertThat(output).contains("did not fit the schema of submit_filter: asked again");
        }

        @Test
        void send_noCallWhenNotForced_logsAskForCall(CapturedOutput output) {
            givenTextThenToolCall("submit_filter");

            client.send(KEY, request("submit_filter", false));

            assertThat(output).contains("came without a call of submit_filter: asked for the call");
        }

        @Test
        void send_answeredAtOnce_logsNoRepeat(CapturedOutput output) {
            givenToolCall("submit_filter");

            client.send(KEY, request("submit_filter", true));

            assertThat(output).doesNotContain("asked again", "asked for the call");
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
            server.expect(requestTo(MESSAGES)).andRespond(error(529, "overloaded-error"));
            server.expect(requestTo(MESSAGES)).andRespond(withException(new SocketTimeoutException("Read timed out")));
            givenToolCall("submit_filter");
            givenModelsOverTwoPages();

            client.send(KEY, request("submit_filter", true));
            client.models(KEY);

            assertThat(output).contains("trying again").doesNotContain(SECRET_PART);
        }

        @ParameterizedTest
        @EnumSource(value = ProviderFailure.class, mode = EnumSource.Mode.EXCLUDE, names = "CANCELLED")
        void failure_namesNoPartOfKey(ProviderFailure failure, CapturedOutput output) {
            givenFailure(
                    failure, failure == ProviderFailure.RATE_LIMITED || failure == ProviderFailure.UNAVAILABLE ? 4 : 1);

            assertThatThrownBy(() -> client.send(KEY, request("submit_filter", true)))
                    .isInstanceOf(ProviderException.class)
                    .hasStackTraceContaining("Anthropic answered")
                    .satisfies(e -> assertThat(stackOf(e)).doesNotContain(SECRET_PART));
            assertThat(output).doesNotContain(SECRET_PART);
        }

        @Test
        void noAnswer_namesNoPartOfKey() {
            server.expect(times(2), requestTo(MESSAGES))
                    .andRespond(withException(new IOException("Connection refused")));

            assertThatThrownBy(() -> client.send(KEY, request("submit_filter", true)))
                    .satisfies(e -> assertThat(stackOf(e)).doesNotContain(SECRET_PART));
        }
    }

    private static String stackOf(Throwable e) {
        java.io.StringWriter text = new java.io.StringWriter();
        e.printStackTrace(new java.io.PrintWriter(text));
        return text.toString();
    }

    private static ResponseCreator toolCall(String tool) {
        String body = read("message-tool.json").replace("submit_filter", tool);
        return withSuccess(body, MediaType.APPLICATION_JSON);
    }

    private static ResponseCreator json(String file) {
        return withSuccess(new ClassPathResource("model/anthropic/" + file), MediaType.APPLICATION_JSON);
    }

    private static org.springframework.test.web.client.response.DefaultResponseCreator error(int status, String file) {
        return withStatus(HttpStatusCode.valueOf(status))
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ClassPathResource("model/anthropic/error-" + file + ".json"));
    }

    private static String read(String file) {
        try {
            return new ClassPathResource("model/anthropic/" + file)
                    .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private record Failing(int status, String file) {}

    private static ProviderRequest requestAt(@Nullable Effort effort, int maxTokens) {
        ProviderRequest usual = request("submit_filter", true);
        return new ProviderRequest(
                usual.model(),
                effort,
                usual.system(),
                usual.turns(),
                usual.tool(),
                usual.webSearches(),
                maxTokens,
                usual.cancel(),
                null);
    }
}
