package io.github.akolpako.jobscrawler.adapter.out.model.gemini;

import io.github.akolpako.jobscrawler.adapter.out.model.http.ProviderDialect;
import io.github.akolpako.jobscrawler.adapter.out.model.http.Refusal;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import tools.jackson.databind.JsonNode;

/**
 * The headers and the refusals of the Gemini API. The key goes in a header of its own, never in the address. A refusal
 * comes in the shape of the Interactions API, with a code in words, or in the older shape of Google, with the number
 * of the status and its name; both are read. A quota of zero is a model the key may not use: waiting adds none.
 *
 * <p>Google documents no refusal of its own for a key without Google Search, which needs billing. So a request that
 * searches reads a refusal for billing or of a permission as the missing search, and also a refusal for a quota that
 * names no limit. The limit of a model, zero included, names the model and the limit, and keeps its own kind.
 */
final class GeminiDialect implements ProviderDialect {

    static final String REVISION = "2026-05-20";

    private static final Pattern NO_QUOTA = Pattern.compile("limit:\\s*0(?![.,]?\\d)");
    private static final Pattern TOO_LONG = Pattern.compile("(?i)token count.*exceed|too many tokens");
    private static final Pattern SEARCH_NOT_PAID = Pattern.compile(
            "(?is)(search|grounding).*(billing|free tier|paid)|(billing|free tier|paid).*(search|grounding)");

    private final boolean searching;

    /** @param searching whether the requests it reads the refusals of search the web */
    GeminiDialect(boolean searching) {
        this.searching = searching;
    }

    @Override
    public String name() {
        return ProviderKind.GEMINI.display();
    }

    @Override
    public void authorize(HttpHeaders headers, ProviderAccess access) {
        switch (access) {
            case ProviderAccess.Key(var key) -> headers.set("x-goog-api-key", key.value());
        }
        headers.set("Api-Revision", REVISION);
    }

    @Override
    public ProviderException failure(Refusal refusal) {
        JsonNode error = refusal.body().path("error");
        String code = GeminiClient.string(error.path("code"));
        if (code == null) {
            code = GeminiClient.string(error.path("status"));
        }
        String words = GeminiClient.text(error.path("message"), "");
        ProviderFailure kind = kind(refusal.status(), code == null ? "" : code, words, error);
        if (searching && isNoSearch(refusal.status(), kind, words)) {
            kind = ProviderFailure.WEB_SEARCH_UNAVAILABLE;
        }
        String requestId = refusal.headers().getFirst("x-request-id");
        String message = name() + " answered " + refusal.path() + " with " + refusal.status() + " "
                + (code == null ? "unknown_error" : code) + " (request-id "
                + (requestId == null ? "none" : requestId) + ")";
        if (kind == ProviderFailure.WEB_SEARCH_UNAVAILABLE) {
            message += ": the key gives no Google Search, which needs billing at Google and a quota of searches";
        } else if (kind == ProviderFailure.REJECTED_REQUEST) {
            message += ": " + words;
        }
        return new ProviderException(kind, message);
    }

    private static ProviderFailure kind(int status, String code, String words, JsonNode error) {
        if (isWrongKey(words, error)) {
            return ProviderFailure.KEY_REJECTED;
        }
        if (isBilling(status, code, words)) {
            return ProviderFailure.BILLING;
        }
        if ("model_not_found".equals(code)) {
            return ProviderFailure.MODEL_UNAVAILABLE;
        }
        return switch (status) {
            case 401, 403 -> ProviderFailure.KEY_REJECTED;
            case 404 -> ProviderFailure.MODEL_UNAVAILABLE;
            case 413 -> ProviderFailure.TOO_LARGE;
            case 429 ->
                NO_QUOTA.matcher(words).find() ? ProviderFailure.MODEL_UNAVAILABLE : ProviderFailure.RATE_LIMITED;
            default -> {
                if (status >= 500) {
                    yield ProviderFailure.UNAVAILABLE;
                }
                yield TOO_LONG.matcher(words).find() ? ProviderFailure.TOO_LARGE : ProviderFailure.REJECTED_REQUEST;
            }
        };
    }

    private static boolean isNoSearch(int status, ProviderFailure kind, String words) {
        return switch (kind) {
            case BILLING -> true;
            case KEY_REJECTED -> status == 403;
            case RATE_LIMITED ->
                isUnnamedQuota(words) || SEARCH_NOT_PAID.matcher(words).find();
            default -> SEARCH_NOT_PAID.matcher(words).find();
        };
    }

    private static boolean isUnnamedQuota(String words) {
        return words.contains("exceeded your current quota") && !words.contains("limit:");
    }

    /** The older shape refuses a wrong key as a bad request. */
    private static boolean isWrongKey(String words, JsonNode error) {
        for (JsonNode detail : error.path("details")) {
            if ("API_KEY_INVALID".equals(GeminiClient.string(detail.path("reason")))) {
                return true;
            }
        }
        return words.contains("API key not valid");
    }

    private static boolean isBilling(int status, String code, String words) {
        return status == 402
                || "failed_precondition".equalsIgnoreCase(code)
                        && words.toLowerCase(Locale.ROOT).contains("billing");
    }
}
