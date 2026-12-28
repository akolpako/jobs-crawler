package io.github.akolpako.jobscrawler.adapter.out.model.http;

import io.github.akolpako.jobscrawler.adapter.out.source.RetryAfter;
import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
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
 * One call to the API of a provider with its retries. A limit of requests waits as {@code retry-after} says (at most a
 * minute) or 2, 4, 8 seconds, an overload or a failure of the provider 2, 4, 8 seconds, four attempts in all; a call
 * that got no answer is tried once more. A pause is cut short once the caller gives the call up. A call with a deadline
 * gets for each attempt the time that is left, and no attempt that would start past it. Nothing here logs
 * a header or a body: a line of the log and the text of an exception name the path and what the
 * {@link ProviderDialect} says of the refusal.
 */
public final class ProviderHttp {

    static final int ATTEMPTS = 4;
    static final List<Duration> BACKOFF = List.of(Duration.ofSeconds(2), Duration.ofSeconds(4), Duration.ofSeconds(8));
    public static final Duration MAX_RETRY_AFTER = Duration.ofMinutes(1);

    private static final Logger log = LoggerFactory.getLogger(ProviderHttp.class);
    private static final int NETWORK_RETRIES = 1;
    private static final int TOO_MANY_REQUESTS = 429;
    private static final Set<ProviderFailure> LASTING =
            Set.of(ProviderFailure.BILLING, ProviderFailure.MODEL_UNAVAILABLE, ProviderFailure.WEB_SEARCH_UNAVAILABLE);

    private final ProviderDialect dialect;
    private final HttpClients clients;
    private final JsonMapper json;
    private final Pauses pauses;
    private final Clock clock;

    public ProviderHttp(ProviderDialect dialect, HttpClients clients, JsonMapper json, Pauses pauses, Clock clock) {
        this.dialect = dialect;
        this.clients = clients;
        this.json = json;
        this.pauses = pauses;
        this.clock = clock;
    }

    public JsonNode get(ProviderAccess access, String path) {
        return call(access, HttpMethod.GET, path, null, Patience.USUAL);
    }

    /** One attempt, for a caller who waits: no answer and a refusal both end it. */
    public JsonNode getOnce(ProviderAccess access, String path) {
        Answer answer;
        try {
            answer = exchange(clients.usual(), access, HttpMethod.GET, path, null);
        } catch (ResourceAccessException | UncheckedIOException e) {
            throw unanswered(path, e);
        }
        if (answer.status() / 100 != 2) {
            throw dialect.failure(refusal(answer, path));
        }
        return parse(answer, path);
    }

    public JsonNode post(ProviderAccess access, String path, JsonNode body, Patience patience) {
        return call(access, HttpMethod.POST, path, json.writeValueAsBytes(body), patience);
    }

    private JsonNode call(
            ProviderAccess access, HttpMethod method, String path, byte @Nullable [] body, Patience patience) {
        int unanswered = 0;
        int attempt = 1;
        while (true) {
            RestClient client = clientFor(patience, path);
            Answer answer;
            try {
                answer = exchange(client, access, method, path, body);
            } catch (ResourceAccessException | UncheckedIOException e) {
                if (unanswered++ == NETWORK_RETRIES) {
                    throw unanswered(path, e);
                }
                log.warn("{} gave no answer to {} ({}), trying again", dialect.name(), path, causeOf(e));
                continue;
            }
            if (answer.status() / 100 == 2) {
                return parse(answer, path);
            }
            Refusal refusal = refusal(answer, path);
            ProviderException failure = dialect.failure(refusal);
            Duration wait = retryWait(refusal, failure, attempt);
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
                    ProviderFailure.UNAVAILABLE,
                    dialect.name() + " gave no answer to " + path + " in the time of the call");
        }
        return clients.within().apply(left);
    }

    private Answer exchange(
            RestClient client, ProviderAccess access, HttpMethod method, String path, byte @Nullable [] body) {
        RestClient.RequestBodySpec request = client.method(method)
                .uri(path)
                .headers(headers -> dialect.authorize(headers, access))
                .accept(MediaType.APPLICATION_JSON);
        // As bytes: the log of the Spring client on DEBUG would print a text, and a body may hold a CV.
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

    private ProviderException unanswered(String path, RuntimeException e) {
        return new ProviderException(
                ProviderFailure.UNAVAILABLE, dialect.name() + " gave no answer to " + path + ": " + causeOf(e), e);
    }

    private static String causeOf(RuntimeException e) {
        return NestedExceptionUtils.getMostSpecificCause(e).getClass().getSimpleName();
    }

    private JsonNode parse(Answer answer, String path) {
        try {
            return json.readTree(answer.body());
        } catch (JacksonException e) {
            throw new ProviderException(
                    ProviderFailure.UNAVAILABLE,
                    dialect.name() + " answered " + path + " with a body that is not JSON",
                    e);
        }
    }

    private @Nullable Duration retryWait(Refusal refusal, ProviderException failure, int attempt) {
        // An account without credit, or a key without a quota for what it asks, may be refused with the status of a
        // limit of requests; waiting adds none.
        if (attempt >= ATTEMPTS || LASTING.contains(failure.failure())) {
            return null;
        }
        Duration backoff = BACKOFF.get(attempt - 1);
        if (refusal.status() == TOO_MANY_REQUESTS) {
            Instant until = RetryAfter.of(refusal.headers(), clock);
            if (until == null) {
                return backoff;
            }
            Duration asked = Duration.between(clock.instant(), until);
            return asked.isNegative() ? Duration.ZERO : min(asked, MAX_RETRY_AFTER);
        }
        return dialect.isTemporary(refusal) ? backoff : null;
    }

    private static Duration min(Duration a, Duration b) {
        return a.compareTo(b) <= 0 ? a : b;
    }

    /** Sleeps {@code wait} in steps of {@link Pauses#poll}, asking before each whether the call was given up. */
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
                Duration step = min(left, pauses.poll());
                pauses.sleeper().sleep(step);
                left = left.minus(step);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProviderException(
                    ProviderFailure.UNAVAILABLE, "Interrupted while waiting to ask " + dialect.name() + " again", e);
        }
    }

    private Refusal refusal(Answer answer, String path) {
        return new Refusal(path, answer.status(), answer.headers(), errorOf(answer));
    }

    private JsonNode errorOf(Answer answer) {
        try {
            return json.readTree(answer.body());
        } catch (JacksonException e) {
            return json.createObjectNode();
        }
    }

    private record Answer(int status, HttpHeaders headers, byte[] body) {}
}
