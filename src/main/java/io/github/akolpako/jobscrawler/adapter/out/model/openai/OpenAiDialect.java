package io.github.akolpako.jobscrawler.adapter.out.model.openai;

import io.github.akolpako.jobscrawler.adapter.out.model.http.ProviderDialect;
import io.github.akolpako.jobscrawler.adapter.out.model.http.Refusal;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import tools.jackson.databind.JsonNode;

/**
 * The headers and the refusals of OpenAI. A refusal is told by its status, its code and the id of the request; an
 * account without credit or past its budget is refused with the status of a limit of requests, told apart by the
 * code.
 */
final class OpenAiDialect implements ProviderDialect {

    private static final Set<String> BILLING_CODES = Set.of(
            "insufficient_quota",
            "credit_balance_exhausted",
            "organization_spend_limit_exceeded",
            "project_spend_limit_exceeded",
            "api_key_spend_limit_exceeded",
            "organization_usage_limit_exceeded");

    @Override
    public String name() {
        return ProviderKind.OPENAI.display();
    }

    @Override
    public void authorize(HttpHeaders headers, ProviderAccess access) {
        switch (access) {
            case ProviderAccess.Key(var key) -> headers.setBearerAuth(key.value());
        }
    }

    @Override
    public ProviderException failure(Refusal refusal) {
        JsonNode error = refusal.body().path("error");
        String code = OpenAiClient.string(error.path("code"));
        String type = OpenAiClient.string(error.path("type"));
        String requestId = refusal.headers().getFirst("x-request-id");
        ProviderFailure kind = kind(refusal.status(), code, type);
        String message = name() + " answered " + refusal.path() + " with " + refusal.status() + " "
                + (code != null ? code : type != null ? type : "unknown_error") + " (request-id "
                + (requestId == null ? "none" : requestId) + ")";
        if (kind == ProviderFailure.REJECTED_REQUEST) {
            message += ": " + OpenAiClient.text(error.path("message"), "");
        }
        return new ProviderException(kind, message);
    }

    static boolean isBilling(@Nullable String code, @Nullable String type) {
        return code != null && BILLING_CODES.contains(code) || type != null && BILLING_CODES.contains(type);
    }

    private static ProviderFailure kind(int status, @Nullable String code, @Nullable String type) {
        if (isBilling(code, type)) {
            return ProviderFailure.BILLING;
        }
        if ("model_not_found".equals(code)) {
            return ProviderFailure.MODEL_UNAVAILABLE;
        }
        if ("context_length_exceeded".equals(code)) {
            return ProviderFailure.TOO_LARGE;
        }
        return switch (status) {
            case 401, 403 -> ProviderFailure.KEY_REJECTED;
            case 402 -> ProviderFailure.BILLING;
            case 404 -> ProviderFailure.MODEL_UNAVAILABLE;
            case 413 -> ProviderFailure.TOO_LARGE;
            case 429 -> ProviderFailure.RATE_LIMITED;
            default -> status >= 500 ? ProviderFailure.UNAVAILABLE : ProviderFailure.REJECTED_REQUEST;
        };
    }
}
