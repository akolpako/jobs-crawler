package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import io.github.akolpako.jobscrawler.domain.run.RequestEndpoint;
import io.github.akolpako.jobscrawler.domain.run.RequestOutcome;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;

/**
 * The attempts of one session, in the order sent. An attempt that names what the previous one named, after that one
 * got no answer it could use, is its repeat: the caller retries a request at once, before any other. Only the names
 * of the cookies an answer sets are kept, never their values.
 */
final class RequestJournal {

    static final String FABRIC = "x-li-fabric";
    static final String POP = "x-li-pop";

    private final List<SourceRequest> requests = new ArrayList<>();

    List<SourceRequest> requests() {
        return List.copyOf(requests);
    }

    void add(Sent sent, Instant endedAt, Heard heard) {
        long ms = Math.max(0, Duration.between(sent.at(), endedAt).toMillis());
        requests.add(new SourceRequest(
                requests.size() + 1,
                sent.endpoint(),
                sent.target(),
                attempt(sent),
                sent.at(),
                ms,
                heard.status(),
                heard.outcome(),
                heard.fabric(),
                heard.pop(),
                heard.retryAfter(),
                heard.setCookieNames(),
                null,
                null));
    }

    /**
     * Renames the outcome of the last attempt when the request reads in its answer what the status does not say: a
     * captcha page sent with 200 is a block, a 200 page the request cannot read is an error.
     */
    void endLastAs(RequestOutcome outcome) {
        if (requests.isEmpty()) {
            throw new IllegalStateException("no attempt to rename");
        }
        SourceRequest last = requests.removeLast();
        requests.add(new SourceRequest(
                last.n(),
                last.endpoint(),
                last.target(),
                last.attempt(),
                last.sentAt(),
                last.ms(),
                last.status(),
                outcome,
                last.fabric(),
                last.pop(),
                last.retryAfter(),
                last.setCookieNames(),
                last.search(),
                last.found()));
    }

    private int attempt(Sent sent) {
        if (requests.isEmpty()) {
            return 1;
        }
        SourceRequest last = requests.getLast();
        boolean repeat = last.outcome() != RequestOutcome.OK
                && last.endpoint() == sent.endpoint()
                && last.target().equals(sent.target());
        return repeat ? last.attempt() + 1 : 1;
    }

    /**
     * What an attempt asked for and when it left.
     *
     * @param target {@code start=10} for a search page, the posting's number
     */
    record Sent(RequestEndpoint endpoint, String target, Instant at) {}

    /**
     * What came back.
     *
     * @param status     {@code null} when no answer came
     * @param fabric     {@code null} when the answer had no such header
     * @param pop        {@code null} when the answer had no such header
     * @param retryAfter {@code null} when the answer had no such header
     */
    record Heard(
            @Nullable Integer status,
            RequestOutcome outcome,
            @Nullable String fabric,
            @Nullable String pop,
            @Nullable String retryAfter,
            List<String> setCookieNames) {

        static Heard answer(int status, RequestOutcome outcome, HttpHeaders headers) {
            return new Heard(
                    status,
                    outcome,
                    headers.getFirst(FABRIC),
                    headers.getFirst(POP),
                    headers.getFirst(HttpHeaders.RETRY_AFTER),
                    headers.getOrEmpty(HttpHeaders.SET_COOKIE).stream()
                            .map(GuestCookies::name)
                            .flatMap(Optional::stream)
                            .toList());
        }

        static Heard noAnswer(RequestOutcome outcome) {
            return new Heard(null, outcome, null, null, null, List.of());
        }
    }
}
