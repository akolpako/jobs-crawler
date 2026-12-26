package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.port.in.model.KeySummary;
import io.github.akolpako.jobscrawler.application.port.in.model.ManageProvidersUseCase;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelOption;
import io.github.akolpako.jobscrawler.application.port.in.model.Pricing;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderInUseException;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderOption;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderState;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderUnreachableException;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.KeyCheckOutcome;
import io.github.akolpako.jobscrawler.domain.model.ModelRefusal;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@RestSliceTest
class ProviderControllerTest {

    private static final String ANTHROPIC = "/api/model/providers/anthropic";
    private static final String KEY_JSON = "{\"key\": \"" + ModelKeyFixture.KEY + "\"}";
    private static final String SECRET_PART = "0000000000000000";
    private static final Instant CHECKED_AT = Instant.parse("2026-12-05T09:01:00Z");
    private static final ProviderOption ACCEPTED = new ProviderOption(
            ProviderKind.ANTHROPIC,
            ProviderState.ACCEPTED,
            KeySummary.of(ModelKeyFixture.create()
                    .withCheck(CHECKED_AT, KeyCheckOutcome.ACCEPTED)
                    .build()),
            CHECKED_AT,
            true,
            List.of(new ModelOption(
                    "claude-haiku-5-5",
                    "Claude Haiku 5.5",
                    List.of(Effort.LOW, Effort.HIGH),
                    Effort.HIGH,
                    true,
                    Pricing.KNOWN,
                    Map.of(AiTask.RATING, new BigDecimal("0.0800")))),
            Map.of("claude-haiku-3-5", "Claude Haiku 3.5"));
    private static final String ACCEPTED_JSON = """
            {"provider": "anthropic", "name": "Anthropic", "state": "accepted", "hint": "AbCd",
             "savedAt": "2026-12-05T09:00:00Z", "checkedAt": "2026-12-05T09:01:00Z", "checkOutcome": "accepted",
             "modelsAsOf": "2026-12-05T09:01:00Z", "webSearch": true,
             "modelNames": {"claude-haiku-3-5": "Claude Haiku 3.5"},
             "models": [{"id": "claude-haiku-5-5", "name": "Claude Haiku 5.5", "efforts": ["low", "high"],
                         "defaultEffort": "high", "webSearch": true, "pricing": "known",
                         "costs": [{"task": "rating", "usd": 0.0800}]}]}""";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private ManageProvidersUseCase providers;

    @Test
    void put_key_answersWithTheProviderAndNoKey() {
        given(providers.save(ProviderKind.ANTHROPIC, ProviderAccess.of(new ApiKey(ModelKeyFixture.KEY))))
                .willReturn(ACCEPTED);

        MvcTestResult result = put(ANTHROPIC, KEY_JSON);

        assertThat(result).hasStatusOk().bodyJson().isStrictlyEqualTo(ACCEPTED_JSON);
    }

    @ParameterizedTest
    @ValueSource(strings = {"sk-test-0000000000000000 AbCd", "sk-0000", "sk-test-0000000000000000AbCd\\u00e4"})
    void put_badForm_isRefusedWithoutValue(String key) {
        MvcTestResult result = put(ANTHROPIC, "{\"key\": \"" + key + "\"}");

        ProblemAssert.assertThat(result)
                .isProblem(
                        HttpStatus.BAD_REQUEST, "The key must be 20 to 300 printable ASCII characters without spaces");
        assertThat(result).bodyText().doesNotContain("0000", "AbCd", String.valueOf(key.length()));
        verify(providers, never()).save(any(), any());
    }

    @Test
    void put_noKey_returnsBadRequest() {
        ProblemAssert.assertThat(put(ANTHROPIC, "{}")).isProblem(HttpStatus.BAD_REQUEST, "key is required");
    }

    @Test
    void put_keyRejectedByProvider_returnsBadRequestWithoutKey() {
        given(providers.save(ProviderKind.ANTHROPIC, ProviderAccess.of(new ApiKey(ModelKeyFixture.KEY))))
                .willThrow(new InvalidValueException(ModelRefusal.KEY_REJECTED.with("Anthropic")));

        MvcTestResult result = put(ANTHROPIC, KEY_JSON);

        ProblemAssert.assertThat(result)
                .isProblem(HttpStatus.BAD_REQUEST, "Anthropic did not accept the key: check it or create a new one");
        assertThat(result).bodyText().doesNotContain(SECRET_PART);
    }

    @Test
    void put_unknownProvider_returnsBadRequest() {
        assertThat(put("/api/model/providers/nobody", KEY_JSON)).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void check_stored_answersWithTheProvider() {
        given(providers.check(ProviderKind.ANTHROPIC)).willReturn(ACCEPTED);

        assertThat(mvc.post().uri(ANTHROPIC + "/check"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo(ACCEPTED_JSON);
    }

    @Test
    void check_unreachable_returnsServiceUnavailable() {
        given(providers.check(ProviderKind.ANTHROPIC))
                .willThrow(new ProviderUnreachableException(ProviderKind.ANTHROPIC, new IllegalStateException("down")));

        ProblemAssert.assertThat(mvc.post().uri(ANTHROPIC + "/check"))
                .isProblem(HttpStatus.SERVICE_UNAVAILABLE, "Anthropic cannot be reached now: try again later");
    }

    @Test
    void delete_unused_deletesWithoutRelease() {
        assertThat(mvc.delete().uri(ANTHROPIC)).hasStatus(HttpStatus.NO_CONTENT);

        verify(providers).delete(ProviderKind.ANTHROPIC, false);
    }

    @Test
    void delete_release_frees() {
        assertThat(mvc.delete().uri(ANTHROPIC + "?release=true")).hasStatus(HttpStatus.NO_CONTENT);

        verify(providers).delete(ProviderKind.ANTHROPIC, true);
    }

    @Test
    void delete_inUse_returnsConflictWithTheTasks() {
        willThrow(new ProviderInUseException(ProviderKind.ANTHROPIC, List.of(AiTask.HARD_RULES, AiTask.CV_FIT)))
                .given(providers)
                .delete(ProviderKind.ANTHROPIC, false);

        MvcTestResult result = mvc.delete().uri(ANTHROPIC).exchange();

        ProblemAssert.assertThat(result)
                .isProblem(
                        HttpStatus.CONFLICT,
                        "Anthropic is in use, tasks left without a model: 2. Choose other models for them, "
                                + "or delete it together with their choices");
        assertThat(result).bodyJson().extractingPath("$.tasks").asArray().containsExactly("hard_rules", "cv_fit");
    }

    private MvcTestResult put(String uri, String body) {
        return mvc.put()
                .uri(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }
}
