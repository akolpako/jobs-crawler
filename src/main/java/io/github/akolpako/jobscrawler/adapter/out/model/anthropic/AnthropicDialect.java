package io.github.akolpako.jobscrawler.adapter.out.model.anthropic;

import static io.github.akolpako.jobscrawler.adapter.out.model.anthropic.AnthropicClient.text;

import io.github.akolpako.jobscrawler.adapter.out.model.http.ProviderDialect;
import io.github.akolpako.jobscrawler.adapter.out.model.http.Refusal;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import org.springframework.http.HttpHeaders;
import tools.jackson.databind.JsonNode;

/** The headers and the refusals of Anthropic. A refusal is told by its status, its type and the id of the request. */
final class AnthropicDialect implements ProviderDialect {

    static final String VERSION = "2023-06-01";

    private static final int OVERLOADED = 529;

    @Override
    public String name() {
        return ProviderKind.ANTHROPIC.display();
    }

    @Override
    public void authorize(HttpHeaders headers, ProviderAccess access) {
        switch (access) {
            case ProviderAccess.Key(var key) -> headers.set("x-api-key", key.value());
        }
        headers.set("anthropic-version", VERSION);
    }

    @Override
    public boolean isTemporary(Refusal refusal) {
        boolean temporary = refusal.status() == OVERLOADED || ProviderDialect.super.isTemporary(refusal);
        return temporary && !"false".equalsIgnoreCase(refusal.headers().getFirst("x-should-retry"));
    }

    @Override
    public ProviderException failure(Refusal refusal) {
        JsonNode error = refusal.body().path("error");
        String requestId = refusal.headers().getFirst("request-id");
        if (requestId == null) {
            requestId = text(refusal.body().path("request_id"), "none");
        }
        ProviderFailure kind = kind(refusal.status());
        String message = name() + " answered " + refusal.path() + " with " + refusal.status() + " "
                + text(error.path("type"), "unknown_error") + " (request-id " + requestId + ")";
        if (kind == ProviderFailure.REJECTED_REQUEST) {
            message += ": " + text(error.path("message"), "");
        }
        return new ProviderException(kind, message);
    }

    private static ProviderFailure kind(int status) {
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
