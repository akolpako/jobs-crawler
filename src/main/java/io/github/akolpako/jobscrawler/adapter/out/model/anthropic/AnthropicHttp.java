package io.github.akolpako.jobscrawler.adapter.out.model.anthropic;

import io.github.akolpako.jobscrawler.adapter.out.source.RetryAfter;
import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.application.shared.Sleeper;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * One call to the API of Anthropic with its retries. A limit of requests waits as {@code retry-after} says (at most a
 * minute) or 2, 4, 8 seconds, an overload or a failure of the provider 2, 4, 8 seconds, four attempts in all; a call
 * that got no answer is tried once more. A pause is cut short once the caller gives the call up. A call with a deadline
 * gets for each attempt the time that is left, and no attempt that would start past it. Nothing here logs
 * a header or a body: a line of the log and the text of an exception name the status, the type of the error and the
 * id of the request.
 */
final class AnthropicHttp {

    static final int ATTEMPTS = 4;
    static final List<Duration> BACKOFF = List.of(Duration.ofSeconds(2), Duration.ofSeconds(4), Duration.ofSeconds(8));
    static final Duration MAX_RETRY_AFTER = Duration.ofMinutes(1);
    static final String VERSION = "2023-06-01";

    private static final Logger log = LoggerFactory.getLogger(AnthropicHttp.class);
    private static final int NETWORK_RETRIES = 1;

    private final Clients clients;
    private final JsonMapper json;
    private final Sleeper sleeper;
    private final Duration poll;
    private final Clock clock;

    /** @param poll how often a pause asks whether the call was given up */
    AnthropicHttp(Clients clients, JsonMapper json, Sleeper sleeper, Duration poll, Clock clock) {
        this.clients = clients;
        this.json = json;
        this.sleeper = sleeper;
        this.poll = poll;
        this.clock = clock;
    }

    JsonNode get(ApiKey key, String path) {
        return call(key, HttpMethod.GET, path, null, Patience.USUAL);
    }

    /** One attempt, for a caller who waits: no answer and a refusal both end it. */
    JsonNode getOnce(ApiKey key, String path) {
        Answer answer;
        try {
            answer = exchange(clients.usual(), key, HttpMethod.GET, path, null);
        } catch (ResourceAccessException | UncheckedIOException e) {
            throw unanswered(path, e);
        }
        if (answer.status() / 100 != 2) {
            throw failure(answer, path);
        }
        return parse(answer, path);
    }

    JsonNode post(ApiKey key, String path, JsonNode body, Patience patience) {
        return call(key, HttpMethod.POST, path, json.writeValueAsString(body), patience);
    }

    private JsonNode call(ApiKey key, HttpMethod method, String path, @Nullable String body, Patience patience) {
        int unanswered = 0;
        int attempt = 1;
        while (true) {
            RestClient client = clientFor(patience, path);
            Answer answer;
            try {
                answer = exchange(client, key, method, path, body);
            } catch (ResourceAccessException | UncheckedIOException e) {
                if (unanswered++ == NETWORK_RETRIES) {
                    throw unanswered(path, e);
                }
                log.warn("Anthropic gave no answer to {} ({}), trying again", path, causeOf(e));
                continue;
            }
            if (answer.status() / 100 == 2) {
                return parse(answer, path);
            }
            ProviderException failure = failure(answer, path);
            Duration wait = retryWait(answer, attempt);
            if (wait == null || patience.endsWithin(wait, clock.instant())) {
                throw failure;
            }
            log.warn("{}, trying again in {} s", failure.getMessage(), wait.toSeconds());
            pause(wait, patience.cancel(), path);
            attempt++;
        }
    }

    private RestClient clientFor(Patience patience, String path) {
        Instant deadline = patience.deadline();
        if (deadline == null) {
            return clients.usual();
        }
        Duration left = Duration.between(clock.instant(), deadline);
        if (!left.isPositive()) {
            throw new ProviderException(
                    ProviderFailure.UNAVAILABLE, "Anthropic gave no answer to " + path + " in the time of the call");
        }
        return clients.within().apply(left);
    }

    private static Answer exchange(
            RestClient client, ApiKey key, HttpMethod method, String path, @Nullable String body) {
        RestClient.RequestBodySpec request = client.method(method)
                .uri(path)
                .header("x-api-key", key.value())
                .header("anthropic-version", VERSION)
                .accept(MediaType.APPLICATION_JSON);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).body(body);
        }
        return request.exchange((sent, response) -> {
            try {
                return new Answer(
                        response.getStatusCode().value(),
                        response.getHeaders(),
                        response.getBody().readAllBytes());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    private static ProviderException unanswered(String path, RuntimeException e) {
        return new ProviderException(
                ProviderFailure.UNAVAILABLE, "Anthropic gave no answer to " + path + ": " + causeOf(e), e);
    }

    private static String causeOf(RuntimeException e) {
        return NestedExceptionUtils.getMostSpecificCause(e).getClass().getSimpleName();
    }

    private JsonNode parse(Answer answer, String path) {
        try {
            return json.readTree(answer.body());
        } catch (JacksonException e) {
            throw new ProviderException(
                    ProviderFailure.UNAVAILABLE, "Anthropic answered " + path + " with a body that is not JSON", e);
        }
    }

    private @Nullable Duration retryWait(Answer answer, int attempt) {
        if (attempt >= ATTEMPTS) {
            return null;
        }
        Duration backoff = BACKOFF.get(attempt - 1);
        int status = answer.status();
        if (status == 429) {
            Instant until = RetryAfter.of(answer.headers(), clock);
            if (until == null) {
                return backoff;
            }
            Duration asked = Duration.between(clock.instant(), until);
            return asked.isNegative() ? Duration.ZERO : min(asked, MAX_RETRY_AFTER);
        }
        boolean retryable = status == 500 || status == 502 || status == 503 || status == 504 || status == 529;
        boolean refused = "false".equalsIgnoreCase(answer.headers().getFirst("x-should-retry"));
        return retryable && !refused ? backoff : null;
    }

    private static Duration min(Duration a, Duration b) {
        return a.compareTo(b) <= 0 ? a : b;
    }

    /** Sleeps {@code wait} in steps of {@link #poll}, asking before each whether the call was given up. */
    private void pause(Duration wait, CallCancel cancel, String path) {
        try {
            Duration left = wait;
            while (true) {
                if (cancel.cancelled()) {
                    throw new ProviderException(
                            ProviderFailure.CANCELLED, "The call to " + path + " was given up while waiting to retry");
                }
                if (!left.isPositive()) {
                    return;
                }
                Duration step = min(left, poll);
                sleeper.sleep(step);
                left = left.minus(step);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProviderException(
                    ProviderFailure.UNAVAILABLE, "Interrupted while waiting to ask Anthropic again", e);
        }
    }

    private ProviderException failure(Answer answer, String path) {
        JsonNode error = errorOf(answer);
        String type = text(error.path("error").path("type"), "unknown_error");
        String requestId = answer.headers().getFirst("request-id");
        if (requestId == null) {
            requestId = text(error.path("request_id"), "none");
        }
        ProviderFailure kind = kind(answer.status());
        String message = "Anthropic answered " + path + " with " + answer.status() + " " + type + " (request-id "
                + requestId + ")";
        if (kind == ProviderFailure.REJECTED_REQUEST) {
            message += ": " + text(error.path("error").path("message"), "");
        }
        return new ProviderException(kind, message);
    }

    private JsonNode errorOf(Answer answer) {
        try {
            return json.readTree(answer.body());
        } catch (JacksonException e) {
            return json.createObjectNode();
        }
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

    static String text(JsonNode node, String fallback) {
        return node.isString() ? node.stringValue() : fallback;
    }

    /**
     * @param usual  waits for an answer as long as the settings say
     * @param within a client that waits no longer than the time given
     */
    record Clients(RestClient usual, Function<Duration, RestClient> within) {}

    /**
     * How long a caller waits for a call with its retries.
     *
     * @param deadline {@code null} when each attempt has the usual time
     */
    record Patience(CallCancel cancel, @Nullable Instant deadline) {

        static final Patience USUAL = new Patience(CallCancel.NEVER, null);

        boolean endsWithin(Duration wait, Instant now) {
            return deadline != null && !now.plus(wait).isBefore(deadline);
        }
    }

    private record Answer(int status, HttpHeaders headers, byte[] body) {}
}
