package io.github.akolpako.jobscrawler.adapter.out.model.gemini;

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

class GeminiClientTest extends ProviderClientContract {

    private static final String API = "https://generativelanguage.googleapis.com";
    private static final String INTERACTIONS = API + "/v1beta/interactions";
    private static final String MODELS = API + "/v1beta/models?pageSize=1000";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-05T12:00:00Z"), ZoneOffset.UTC);
    private static final Map<ProviderFailure, Failing> FAILURES = Map.of(
            ProviderFailure.KEY_REJECTED, new Failing(400, "wrong-key"),
            ProviderFailure.BILLING, new Failing(402, "billing"),
            ProviderFailure.MODEL_UNAVAILABLE, new Failing(404, "model-not-found"),
            ProviderFailure.REJECTED_REQUEST, new Failing(400, "invalid-request"),
            ProviderFailure.TOO_LARGE, new Failing(400, "too-large"),
            ProviderFailure.RATE_LIMITED, new Failing(429, "rate-limit"),
            ProviderFailure.UNAVAILABLE, new Failing(503, "server"));

    private final List<Duration> waits = new ArrayList<>();
    private final RestClient.Builder builder = RestClient.builder().baseUrl(API);
    private final MockRestServiceServer server =
            MockRestServiceServer.bindTo(builder).build();
    private final GeminiClient client = polling(ProviderHttp.MAX_RETRY_AFTER);

    @Override
    protected ProviderClient client() {
        return client;
    }

    @Override
    protected GeminiClient polling(Duration poll) {
        return new GeminiClient(builder, JSON, waits::add, poll, CLOCK);
    }

    @Override
    protected ProviderClient quickAt(URI address, Duration quick) {
        return new GeminiClient(
                RestClient.builder(),
                HttpClientSettings.defaults(),
                new GeminiProperties(address, null, null, quick),
                JSON,
                CLOCK);
    }

    @Override
    protected List<Duration> waits() {
        return waits;
    }

    @Override
    protected String stopReasonOfCall() {
        return "requires_action";
    }

    @Override
    protected List<String> givenModelsOverTwoPages() {
        server.expect(requestTo(MODELS)).andRespond(json("models-page-1.json"));
        server.expect(requestTo(MODELS + "&pageToken=page+two")).andRespond(json("models-page-2.json"));
        return List.of(
                "gemini-3.6-flash",
                "gemini-3.5-flash-lite",
                "gemini-helium",
                "gemini-4-neon",
                "gemini-3.1-pro-preview");
    }

    @Override
    protected TokenUsage givenToolCall(String tool) {
        server.expect(requestTo(INTERACTIONS)).andRespond(toolCall(tool));
        return new TokenUsage(1200, 150, 0, 3000, 0);
    }

    @Override
    protected void givenTextThenToolCall(String tool) {
        server.expect(requestTo(INTERACTIONS)).andRespond(json("response-text.json"));
        server.expect(requestTo(INTERACTIONS))
                .andExpect(jsonPath("$.input[1].signature").value("dGhvdWdodA=="))
                .andExpect(jsonPath("$.input[3].content[0].text")
                        .value("Give your answer now by calling the tool " + tool + "."))
                .andExpect(jsonPath("$.generation_config.tool_choice.allowed_tools.mode")
                        .value("any"))
                .andRespond(toolCall(tool));
    }

    @Override
    protected void givenOnlyText(int answers) {
        server.expect(times(answers), requestTo(INTERACTIONS)).andRespond(json("response-text.json"));
    }

    @Override
    protected void givenPauseThenToolCall(String tool) {
        server.expect(requestTo(INTERACTIONS)).andRespond(json("response-search.json"));
        server.expect(requestTo(INTERACTIONS))
                .andExpect(jsonPath("$.input[2].type").value("google_search_call"))
                .andRespond(toolCall(tool));
    }

    @Override
    protected void givenCutThenToolCall(String tool) {
        server.expect(requestTo(INTERACTIONS)).andRespond(json("response-max-tokens.json"));
        server.expect(requestTo(INTERACTIONS))
                .andExpect(jsonPath("$.generation_config.max_output_tokens").value(8000))
                .andRespond(toolCall(tool));
    }

    @Override
    protected void givenCallCutThenToolCall(String tool) {
        server.expect(requestTo(INTERACTIONS)).andRespond(json("response-max-tokens-tool.json"));
        server.expect(requestTo(INTERACTIONS))
                .andExpect(jsonPath("$.generation_config.max_output_tokens").value(8000))
                .andRespond(toolCall(tool));
    }

    @Override
    protected void givenCallCutTwice(String tool) {
        server.expect(times(2), requestTo(INTERACTIONS)).andRespond(json("response-max-tokens-tool.json"));
    }

    @Override
    protected void givenFailure(ProviderFailure failure, int times) {
        Failing failing = FAILURES.get(failure);
        server.expect(times(times), anything()).andRespond(error(failing.status(), failing.file()));
    }

    @Override
    protected void givenLimitOfRequests(String retryAfter) {
        server.expect(once(), requestTo(INTERACTIONS))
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
        void models_any_sendsKeyInHeaderOnly() {
            server.expect(requestTo(MODELS))
                    .andExpect(method(HttpMethod.GET))
                    .andExpect(header("x-goog-api-key", ModelKeyFixture.KEY))
                    .andExpect(header("Api-Revision", GeminiDialect.REVISION))
                    .andRespond(json("models-page-2.json"));

            assertThat(client.models(KEY)).hasSize(2);
        }

        @Test
        void models_noDisplayName_haveIdAsName() {
            givenModelsOverTwoPages();

            List<OfferedModel> models = client.models(KEY);

            assertThat(models)
                    .filteredOn(model -> model.id().equals("gemini-helium"))
                    .extracting(OfferedModel::name)
                    .containsExactly("gemini-helium");
        }

        @Test
        void models_samePageAgain_failsUnavailable() {
            server.expect(requestTo(MODELS)).andRespond(json("models-page-1.json"));
            server.expect(requestTo(MODELS + "&pageToken=page+two")).andRespond(json("models-page-1.json"));

            assertThatThrownBy(() -> client.models(KEY))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.UNAVAILABLE));
        }
    }

    @Nested
    class Body {

        @Test
        void send_forced_storesNothingAndAllowsOnlyTheTool() {
            server.expect(requestTo(INTERACTIONS))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(header("x-goog-api-key", ModelKeyFixture.KEY))
                    .andExpect(content().json("""
                            {"model": "gemini-3.6-flash", "store": false, "system_instruction": "Judge the batch.",
                             "input": [{"type": "user_input", "content": [{"type": "text", "text": "{}"}]}],
                             "generation_config": {"max_output_tokens": 4000, "thinking_level": "low",
                               "tool_choice": {"allowed_tools": {"mode": "any", "tools": ["submit_filter"]}}},
                             "tools": [{"type": "function", "name": "submit_filter",
                                        "description": "Submit the verdicts", "parameters": {"type": "object"}}]}""", true))
                    .andRespond(toolCall("submit_filter"));

            client.send(KEY, filterRequest("gemini-3.6-flash"));
        }

        @Test
        void send_textBesideCall_keepsText() {
            givenToolCall("submit_filter");

            ProviderReply reply = client.send(KEY, filterRequest("gemini-3.6-flash"));

            assertThat(reply.text()).isEqualTo("Judging the batch.");
        }

        @ParameterizedTest
        @CsvSource({"gemini-3.6-flash, 1200, 0", "gemini-4-neon, 0, 1200", "gemini-helium, 0, 1200"})
        void send_uncachedInput_isBookedAsCacheWriteFromGemini4(String model, long input, long cacheWrite) {
            givenToolCall("submit_filter");

            ProviderReply reply = client.send(KEY, filterRequest(model));

            assertThat(reply.usage()).isEqualTo(new TokenUsage(input, 150, cacheWrite, 3000, 0));
        }

        @Test
        void send_failedInteraction_failsUnavailable() {
            server.expect(requestTo(INTERACTIONS)).andRespond(json("response-failed.json"));

            assertThatThrownBy(() -> client.send(KEY, filterRequest("gemini-3.6-flash")))
                    .hasMessage("Google Gemini failed to answer");
        }

        @Test
        void send_blockedAnswer_givesNoCallWithoutAskingAgain() {
            server.expect(once(), requestTo(INTERACTIONS)).andRespond(json("response-blocked.json"));

            ProviderReply reply = client.send(KEY, briefRequest());

            assertThat(reply.stopReason()).isEqualTo("safety");
            assertThat(reply.toolInput()).isNull();
        }
    }

    @Nested
    class Briefs {

        @Test
        void send_brief_searchesGoogleAndAsksForJson() {
            server.expect(requestTo(INTERACTIONS))
                    .andExpect(jsonPath("$.store").value(false))
                    .andExpect(jsonPath("$.tools[0].type").value("google_search"))
                    .andExpect(jsonPath("$.tools.length()").value(1))
                    .andExpect(jsonPath("$.response_format.mime_type").value("application/json"))
                    .andExpect(jsonPath("$.response_format.schema.type").value("object"))
                    .andExpect(jsonPath("$.generation_config.tool_choice").doesNotExist())
                    .andRespond(json("response-search.json"));

            client.send(KEY, briefRequest());
        }

        @Test
        void send_searched_takesTheTextAsTheAnswer() {
            server.expect(requestTo(INTERACTIONS)).andRespond(json("response-search.json"));

            ProviderReply reply = client.send(KEY, briefRequest());

            assertThat(reply.answer().path("short").stringValue()).isEqualTo("## Example Systems AG");
        }

        @Test
        void send_searched_givesCitedPagesAndSuggestionsAsReceived() {
            server.expect(requestTo(INTERACTIONS)).andRespond(json("response-search.json"));

            ProviderReply reply = client.send(KEY, briefRequest());

            assertThat(reply.pages())
                    .containsExactly(
                            new WebPage("https://example.com/news", "News"),
                            new WebPage("https://example.org/ratings", "Ratings"));
            assertThat(reply.searchSuggestions()).containsExactly("<div class=\"chip\">Example Systems AG</div>");
        }

        @Test
        void send_searched_countsGoogleSearchesThoughtsAndToolTokens() {
            server.expect(requestTo(INTERACTIONS)).andRespond(json("response-search.json"));

            ProviderReply reply = client.send(KEY, briefRequest());

            assertThat(reply.usage()).isEqualTo(new TokenUsage(2900, 500, 0, 0, 2));
        }
    }

    @Nested
    class Refusals {

        @ParameterizedTest
        @CsvSource({
            "429, zero-quota, MODEL_UNAVAILABLE",
            "400, failed-precondition, BILLING",
            "401, authentication, KEY_REJECTED",
            "403, permission, KEY_REJECTED",
            "404, server, MODEL_UNAVAILABLE",
            "413, server, TOO_LARGE",
        })
        void send_withoutSearch_tellsTheKindOfRefusal(int status, String refusal, ProviderFailure failure) {
            server.expect(once(), requestTo(INTERACTIONS)).andRespond(error(status, refusal));

            assertThatThrownBy(() -> client.send(KEY, filterRequest("gemini-3.6-flash")))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(failure));
            assertThat(waits).isEmpty();
        }

        @ParameterizedTest
        @CsvSource({
            "429, unnamed-quota",
            "400, failed-precondition",
            "402, billing",
            "403, permission",
            "400, search-paid",
        })
        void send_searchRefused_failsWebSearchUnavailableWithoutRetry(int status, String refusal) {
            server.expect(once(), requestTo(INTERACTIONS)).andRespond(error(status, refusal));

            assertThatThrownBy(() -> client.send(KEY, briefRequest()))
                    .hasMessageContaining("the key gives no Google Search")
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.WEB_SEARCH_UNAVAILABLE));
            assertThat(waits).isEmpty();
        }

        @Test
        void send_searchOverQuota_staysRateLimited() {
            server.expect(times(4), requestTo(INTERACTIONS)).andRespond(error(429, "quota"));

            assertThatThrownBy(() -> client.send(KEY, briefRequest()))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.RATE_LIMITED));
        }

        @Test
        void send_searchWithModelWithoutQuota_staysModelUnavailable() {
            server.expect(once(), requestTo(INTERACTIONS)).andRespond(error(429, "zero-quota"));

            assertThatThrownBy(() -> client.send(KEY, briefRequest()))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.MODEL_UNAVAILABLE));
        }

        @Test
        void send_unnamedQuotaWithoutSearch_staysRateLimited() {
            server.expect(times(4), requestTo(INTERACTIONS)).andRespond(error(429, "unnamed-quota"));

            assertThatThrownBy(() -> client.send(KEY, filterRequest("gemini-3.6-flash")))
                    .isInstanceOfSatisfying(
                            ProviderException.class,
                            e -> assertThat(e.failure()).isEqualTo(ProviderFailure.RATE_LIMITED));
        }

        @Test
        void rejectedRequest_namesProviderMessageAndRequestId() {
            server.expect(requestTo(INTERACTIONS))
                    .andRespond(error(400, "invalid-request").header("x-request-id", "req_Example"));

            assertThatThrownBy(() -> client.send(KEY, filterRequest("gemini-3.6-flash")))
                    .hasMessage("Google Gemini answered /v1beta/interactions with 400 invalid_request "
                            + "(request-id req_Example): Example message of invalid-request");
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
                "gemini-3.6-flash",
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
        return withSuccess(new ClassPathResource("model/gemini/" + file), MediaType.APPLICATION_JSON);
    }

    private static DefaultResponseCreator error(int status, String refusal) {
        return withStatus(HttpStatusCode.valueOf(status))
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ClassPathResource("model/gemini/error-" + refusal + ".json"));
    }

    private static String read(String file) {
        try {
            return new ClassPathResource("model/gemini/" + file).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private record Failing(int status, String file) {}
}
