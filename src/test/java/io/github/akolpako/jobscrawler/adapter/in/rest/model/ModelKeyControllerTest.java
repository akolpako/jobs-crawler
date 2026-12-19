package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.port.in.model.KeySummary;
import io.github.akolpako.jobscrawler.application.port.in.model.ManageModelKeyUseCase;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderUnreachableException;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.KeyCheckOutcome;
import io.github.akolpako.jobscrawler.domain.model.ModelRefusal;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@RestSliceTest
class ModelKeyControllerTest {

    private static final String NO_KEY_JSON = """
            {"provider": "anthropic", "set": false, "hint": null, "savedAt": null, "checkedAt": null,
             "checkOutcome": null}""";
    private static final String SECRET_PART = "0000000000000000";
    private static final String KEY_FORMAT = "The key must be 20 to 300 printable ASCII characters without spaces";
    private static final KeySummary CHECKED = KeySummary.of(ModelKeyFixture.create()
            .withCheck(Instant.parse("2026-12-05T09:01:00Z"), KeyCheckOutcome.REJECTED)
            .build());

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private ManageModelKeyUseCase keys;

    @BeforeEach
    void provider() {
        given(keys.provider()).willReturn(ProviderKind.ANTHROPIC);
    }

    @Test
    void get_none_returnsNotSet() {
        given(keys.key()).willReturn(Optional.empty());

        assertThat(mvc.get().uri("/api/model/key")).hasStatusOk().bodyJson().isStrictlyEqualTo(NO_KEY_JSON);
    }

    @Test
    void get_checkedKey_returnsHintAndCheckButNoKey() {
        given(keys.key()).willReturn(Optional.of(CHECKED));

        assertThat(mvc.get().uri("/api/model/key")).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                        {"provider": "anthropic", "set": true, "hint": "AbCd", "savedAt": "2026-12-05T09:00:00Z",
                         "checkedAt": "2026-12-05T09:01:00Z", "checkOutcome": "rejected"}""");
    }

    @Test
    void put_key_answersWithoutIt() {
        given(keys.saveKey(new ApiKey(ModelKeyFixture.KEY))).willReturn(CHECKED);

        MvcTestResult result = put("{\"key\": \"" + ModelKeyFixture.KEY + "\"}");

        assertThat(result).hasStatusOk().bodyText().doesNotContain(SECRET_PART);
    }

    @ParameterizedTest
    @ValueSource(strings = {"sk-test-0000000000000000 AbCd", "sk-0000", "sk-test-0000000000000000AbCd\\u00e4"})
    void put_badForm_isRefusedWithoutValue(String key) {
        MvcTestResult result = put("{\"key\": \"" + key + "\"}");

        ProblemAssert.assertThat(result).isProblem(HttpStatus.BAD_REQUEST, KEY_FORMAT);
        assertThat(result).bodyText().doesNotContain("0000", "AbCd", String.valueOf(key.length()));
    }

    @Test
    void put_badForm_savesNothing() {
        put("{\"key\": \"sk-0000\"}");

        verify(keys, never()).saveKey(any());
    }

    @Test
    void put_keyRejectedByProvider_returnsBadRequestWithoutKey() {
        given(keys.saveKey(new ApiKey(ModelKeyFixture.KEY)))
                .willThrow(new InvalidValueException(ModelRefusal.KEY_REJECTED.with(ProviderKind.ANTHROPIC.display())));

        MvcTestResult result = put("{\"key\": \"" + ModelKeyFixture.KEY + "\"}");

        ProblemAssert.assertThat(result)
                .isProblem(HttpStatus.BAD_REQUEST, "Anthropic did not accept the key: check it or create a new one");
        assertThat(result).bodyText().doesNotContain(SECRET_PART);
    }

    @Test
    void put_noKey_returnsBadRequest() {
        ProblemAssert.assertThat(put("{}")).isProblem(HttpStatus.BAD_REQUEST, "key is required");
    }

    @Test
    void delete_key_answersNotSet() {
        assertThat(mvc.delete().uri("/api/model/key")).hasStatusOk().bodyJson().isStrictlyEqualTo(NO_KEY_JSON);
    }

    @Test
    void delete_key_deletesIt() {
        mvc.delete().uri("/api/model/key").exchange();

        verify(keys).deleteKey();
    }

    private MvcTestResult put(String body) {
        return mvc.put()
                .uri("/api/model/key")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    @Test
    void check_any_answersWithOutcome() {
        given(keys.checkKey()).willReturn(CHECKED);

        assertThat(mvc.post().uri("/api/model/key/check"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                        {"provider": "anthropic", "set": true, "hint": "AbCd", "savedAt": "2026-12-05T09:00:00Z",
                         "checkedAt": "2026-12-05T09:01:00Z", "checkOutcome": "rejected"}""");
    }

    @Test
    void check_rejected_returnsBadRequest() {
        given(keys.checkKey())
                .willThrow(new InvalidValueException(ModelRefusal.KEY_REJECTED.with(ProviderKind.ANTHROPIC.display())));

        ProblemAssert.assertThat(mvc.post().uri("/api/model/key/check"))
                .isProblem(HttpStatus.BAD_REQUEST, "Anthropic did not accept the key: check it or create a new one");
    }

    @Test
    void check_unreachable_returnsServiceUnavailable() {
        given(keys.checkKey())
                .willThrow(new ProviderUnreachableException(ProviderKind.ANTHROPIC, new IllegalStateException("down")));

        ProblemAssert.assertThat(mvc.post().uri("/api/model/key/check"))
                .isProblem(HttpStatus.SERVICE_UNAVAILABLE, "Anthropic cannot be reached now: try again later");
    }

    @Test
    void check_noKey_returnsBadRequest() {
        given(keys.checkKey())
                .willThrow(new InvalidValueException(ModelRefusal.KEY_MISSING.with(ProviderKind.ANTHROPIC.display())));

        ProblemAssert.assertThat(mvc.post().uri("/api/model/key/check"))
                .isProblem(HttpStatus.BAD_REQUEST, "Anthropic has no key: save one first");
    }
}
