package io.github.akolpako.jobscrawler.adapter.out.model.openai;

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

import io.github.akolpako.jobscrawler.adapter.out.model.ProviderClient;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderClientContract;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderReply;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderRequest;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderTurn;
import io.github.akolpako.jobscrawler.adapter.out.model.ReplyTool;
import io.github.akolpako.jobscrawler.adapter.out.model.SystemBlock;
import io.github.akolpako.jobscrawler.adapter.out.model.http.ProviderHttp;
import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.company.Company.WebPage;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.test.web.client.response.DefaultResponseCreator;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

class OpenAiClientTest extends ProviderClientContract {

    private static final String API = "https://api.openai.com";
    private static final String RESPONSES = API + "/v1/responses";
    private static final String MODELS = API + "/v1/models?limit=1000";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-05T12:00:00Z"), ZoneOffset.UTC);
    private static final Map<ProviderFailure, Failing> FAILURES = Map.of(
            ProviderFailure.KEY_REJECTED, new Failing(401, "authentication"),
            ProviderFailure.BILLING, new Failing(429, "credit-balance"),
            ProviderFailure.MODEL_UNAVAILABLE, new Failing(404, "model-not-found"),
            ProviderFailure.REJECTED_REQUEST, new Failing(400, "invalid-request"),
            ProviderFailure.TOO_LARGE, new Failing(400, "context-length"),
            ProviderFailure.RATE_LIMITED, new Failing(429, "rate-limit"),
            ProviderFailure.UNAVAILABLE, new Failing(503, "server"));

    private final List<Duration> waits = new ArrayList<>();
    private final RestClient.Builder builder = RestClient.builder().baseUrl(API);
    private final MockRestServiceServer server =
            MockRestServiceServer.bindTo(builder).build();
    private final OpenAiClient client = polling(ProviderHttp.MAX_RETRY_AFTER);

    @Override
    protected ProviderClient client() {
        return client;
    }

    @Override
    protected OpenAiClient polling(Duration poll) {
        return new OpenAiClient(builder, JSON, waits::add, poll, CLOCK);
    }

    @Override
    protected ProviderClient quickAt(URI address, Duration quick) {
        return new OpenAiClient(
                RestClient.builder(),
                HttpClientSettings.defaults(),
                new OpenAiProperties(address, null, null, quick),
                JSON,
                CLOCK);
    }

    @Override
    protected List<Duration> waits() {
        return waits;
    }

    @Override
    protected String stopReasonOfCall() {
        return "completed";
    }

    @Override
    protected List<String> givenModelsOverTwoPages() {
        server.expect(requestTo(MODELS)).andRespond(json("models-page-1.json"));
        server.expect(requestTo(MODELS + "&after=gpt-image-2")).andRespond(json("models-page-2.json"));
        return List.of("gpt-6-luna", "gpt-6.1-terra", "gpt-6.2-sol", "gpt-7-nova", "gpt-5.5");
    }

    @Override
    protected TokenUsage givenToolCall(String tool) {
        server.expect(requestTo(RESPONSES)).andRespond(toolCall(tool));
        return new TokenUsage(1200, 150, 0, 3000, 0);
    }

    @Override
    protected void givenTextThenToolCall(String tool) {
        server.expect(requestTo(RESPONSES)).andRespond(json("response-text.json"));
        server.expect(requestTo(RESPONSES))
                .andExpect(jsonPath("$.input[2].type").value("message"))
                .andExpect(
                        jsonPath("$.input[3].content").value("Give your answer now by calling the tool " + tool + "."))
                .andExpect(jsonPath("$.tool_choice.name").value(tool))
                .andRespond(toolCall(tool));
    }

    @Override
    protected void givenOnlyText(int answers) {
        server.expect(times(answers), requestTo(RESPONSES)).andRespond(json("response-text.json"));
    }

    @Override
    protected void givenPauseThenToolCall(String tool) {
        server.expect(requestTo(RESPONSES)).andRespond(json("response-search.json"));
        server.expect(requestTo(RESPONSES))
                .andExpect(jsonPath("$.input[2].encrypted_content").value("c2VhcmNo"))
                .andExpect(jsonPath("$.input[3].type").value("web_search_call"))
                .andRespond(toolCall(tool));
    }

    @Override
    protected void givenCutThenToolCall(String tool) {
        server.expect(requestTo(RESPONSES)).andRespond(json("response-max-tokens.json"));
        server.expect(requestTo(RESPONSES))
                .andExpect(jsonPath("$.max_output_tokens").value(8000))
                .andRespond(toolCall(tool));
    }

    @Override
    protected void givenCallCutThenToolCall(String tool) {
        server.expect(requestTo(RESPONSES)).andRespond(json("response-max-tokens-tool.json"));
        server.expect(requestTo(RESPONSES))
                .andExpect(jsonPath("$.max_output_tokens").value(8000))
                .andRespond(toolCall(tool));
    }

    @Override
    protected void givenCallCutTwice(String tool) {
        server.expect(times(2), requestTo(RESPONSES)).andRespond(json("response-max-tokens-tool.json"));
    }

    @Override
    protected void givenFailure(ProviderFailure failure, int times) {
        Failing failing = FAILURES.get(failure);
        server.expect(times(times), anything()).andRespond(error(failing.status(), failing.file()));
    }

    @Override
    protected void givenLimitOfRequests(String retryAfter) {
        server.expect(once(), requestTo(RESPONSES))
                .andRespond(error(429, "rate-limit").header("retry-after", retryAfter));
    }

    @Override
    protected void givenNoAnswer(int times) {
        server.expect(times(times), anything()).andRespond(withException(new SocketTimeoutException("Read timed out")));
    }

    @AfterEach
    void allExpectedRequestsSent() {
        server.verify();
    }

    @Nested
    class Models {

        @Test
        void models_tableUnknownHere_haveIdAsNameAndNoAbilities() {
            givenModelsOverTwoPages();

            List<OfferedModel> models = client.models(KEY);

            assertThat(models)
                    .filteredOn(model -> model.id().equals("gpt-5.5"))
                    .containsExactly(OfferedModelFixture.of("gpt-5.5", "gpt-5.5", "none")
                            .deprecated()
                            .withoutLineAndDate()
                            .withCreatedAt(Instant.ofEpochSecond(1_770_000_000))
                            .withWebSearch(null)
                            .withEfforts()
                            .build());
        }

        @Test
        void models_any_sendsKeyAsBearer() {
            server.expect(requestTo(MODELS))
                    .andExpect(method(HttpMethod.GET))
                    .andExpect(header("authorization", "Bearer " + ModelKeyFixture.KEY))
                    .andRespond(json("models-page-2.json"));

            assertThat(client.models(KEY)).hasSize(3);
        }

        @Test
        void models_samePageAgain_failsUnavailable() {
            server.expect(requestTo(MODELS)).andRespond(json("models-page-1.json"));
            server.expect(requestTo(MODELS + "&after=gpt-image-2")).andRespond(json("models-page-1.json"));

            assertThatThrownBy(() -> client.models(KEY))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.UNAVAILABLE));
        }
    }

    @Nested
    class Body {

        @Test
        void send_forced_storesNothingAndForcesStrictFunction() {
            server.expect(requestTo(RESPONSES))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(header("authorization", "Bearer " + ModelKeyFixture.KEY))
                    .andExpect(content().json("""
                            {"model": "gpt-6.1-terra", "store": false, "max_output_tokens": 4000,
                             "parallel_tool_calls": false, "include": ["reasoning.encrypted_content"],
                             "reasoning": {"effort": "low"}, "prompt_cache_options": {"mode": "explicit"},
                             "input": [
                               {"role": "developer", "content": [{"type": "input_text", "text": "Judge the batch.",
                                 "prompt_cache_breakpoint": {"mode": "explicit"}}]},
                               {"role": "user", "content": "{}"}],
                             "tools": [{"type": "function", "name": "submit_filter",
                                        "description": "Submit the verdicts", "strict": true,
                                        "parameters": {"type": "object"}}],
                             "tool_choice": {"type": "function", "name": "submit_filter"}}""", true))
                    .andRespond(toolCall("submit_filter"));

            client.send(KEY, filterRequest("gpt-6.1-terra"));
        }

        @Test
        void send_modelBeforeCacheBreakpoints_marksNone() {
            server.expect(requestTo(RESPONSES))
                    .andExpect(jsonPath("$.prompt_cache_options").doesNotExist())
                    .andExpect(jsonPath("$.input[0].content[0].prompt_cache_breakpoint")
                            .doesNotExist())
                    .andRespond(toolCall("submit_filter"));

            client.send(KEY, filterRequest("gpt-5.5"));
        }

        @Test
        void send_textBesideCall_keepsText() {
            givenToolCall("submit_filter");

            ProviderReply reply = client.send(KEY, filterRequest("gpt-6.1-terra"));

            assertThat(reply.text()).isEqualTo("Judging the batch.");
        }

        @Test
        void send_failedResponse_failsUnavailable() {
            server.expect(requestTo(RESPONSES)).andRespond(json("response-failed.json"));

            assertThatThrownBy(() -> client.send(KEY, filterRequest("gpt-6.1-terra")))
                    .hasMessage("OpenAI failed to answer: server_error");
        }
    }

    @Nested
    class Briefs {

        @Test
        void send_brief_searchesAtMostThreeTimesAndAsksForSources() {
            server.expect(requestTo(RESPONSES))
                    .andExpect(jsonPath("$.tools[1].type").value("web_search"))
                    .andExpect(jsonPath("$.max_tool_calls").value(3))
                    .andExpect(jsonPath("$.tool_choice").value("auto"))
                    .andExpect(jsonPath("$.include[1]").value("web_search_call.action.sources"))
                    .andRespond(toolCall("save_brief"));

            client.send(KEY, briefRequest());
        }

        @Test
        void send_searched_countsSearchActionsOnly() {
            givenPauseThenToolCall("save_brief");

            ProviderReply reply = client.send(KEY, briefRequest());

            assertThat(reply.usage().webSearches()).isEqualTo(2);
        }

        @Test
        void send_callWithoutCitations_givesPagesOfTheSearches() {
            givenPauseThenToolCall("save_brief");

            ProviderReply reply = client.send(KEY, briefRequest());

            assertThat(reply.pages())
                    .extracting(WebPage::url)
                    .containsExactly(
                            "https://example.com/news",
                            "https://example.org/ratings",
                            "https://example.com/news",
                            "https://example.net/interviews");
        }

        @Test
        void send_citedThenCalled_givesCitedPages() {
            server.expect(requestTo(RESPONSES)).andRespond(json("response-search-cited.json"));
            server.expect(requestTo(RESPONSES)).andRespond(toolCall("save_brief"));

            ProviderReply reply = client.send(KEY, briefRequest());

            assertThat(reply.pages())
                    .containsExactly(
                            new WebPage("https://example.org/ratings", "Ratings of Example Systems AG"),
                            new WebPage("https://example.net/interviews", "Interview reports"),
                            new WebPage("https://example.org/ratings", "Ratings of Example Systems AG"));
        }
    }

    @Nested
    class Refusals {

        @ParameterizedTest
        @ValueSource(strings = {"credit-balance", "insufficient-quota", "spend-limit"})
        void send_noCredit_failsBillingWithoutRetry(String refusal) {
            server.expect(once(), requestTo(RESPONSES)).andRespond(error(429, refusal));

            assertThatThrownBy(() -> client.send(KEY, filterRequest("gpt-6.1-terra")))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.BILLING));
            assertThat(waits).isEmpty();
        }

        @Test
        void rejectedRequest_namesProviderMessageAndRequestId() {
            server.expect(requestTo(RESPONSES))
                    .andRespond(error(400, "invalid-request").header("x-request-id", "req_Example"));

            assertThatThrownBy(() -> client.send(KEY, filterRequest("gpt-6.1-terra")))
                    .hasMessage("OpenAI answered /v1/responses with 400 invalid_value (request-id req_Example): "
                            + "Example message of invalid-request");
        }

        @ParameterizedTest
        @CsvSource({"403, KEY_REJECTED", "402, BILLING", "404, MODEL_UNAVAILABLE", "413, TOO_LARGE"})
        void send_statusWithoutKnownCode_isToldByStatus(int status, ProviderFailure failure) {
            server.expect(requestTo(RESPONSES)).andRespond(error(status, "server"));

            assertThatThrownBy(() -> client.send(KEY, filterRequest("gpt-6.1-terra")))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(failure));
        }
    }

    private static ProviderRequest filterRequest(String model) {
        return new ProviderRequest(
                model,
                Effort.LOW,
                List.of(new SystemBlock("Judge the batch.", true)),
                List.of(new ProviderTurn(ProviderTurn.Role.USER, "{}")),
                new ReplyTool("submit_filter", "Submit the verdicts", schema(), true),
                null,
                4000,
                CallCancel.NEVER,
                null);
    }

    private static ProviderRequest briefRequest() {
        return new ProviderRequest(
                "gpt-6.1-terra",
                Effort.LOW,
                List.of(new SystemBlock("Write a brief.", false)),
                List.of(new ProviderTurn(ProviderTurn.Role.USER, "Example Systems AG")),
                new ReplyTool("save_brief", "Save the brief", schema(), false),
                3,
                4000,
                CallCancel.NEVER,
                null);
    }

    private static JsonNode schema() {
        return JSON.readTree("{\"type\": \"object\"}");
    }

    private static ResponseCreator toolCall(String tool) {
        return withSuccess(read("response-tool.json").replace("submit_filter", tool), MediaType.APPLICATION_JSON);
    }

    private static ResponseCreator json(String file) {
        return withSuccess(new ClassPathResource("model/openai/" + file), MediaType.APPLICATION_JSON);
    }

    private static DefaultResponseCreator error(int status, String refusal) {
        return withStatus(HttpStatusCode.valueOf(status))
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ClassPathResource("model/openai/error-" + refusal + ".json"));
    }

    private static String read(String file) {
        try {
            return new ClassPathResource("model/openai/" + file).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private record Failing(int status, String file) {}
}
