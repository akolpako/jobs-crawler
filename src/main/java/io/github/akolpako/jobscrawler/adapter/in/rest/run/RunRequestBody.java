package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.run.RequestEndpoint;
import io.github.akolpako.jobscrawler.domain.run.RequestOutcome;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One attempt a run sent to its site.
 *
 * @param n              the number of the attempt in the run, repeats included, from 1
 * @param endpoint       {@code search} or {@code posting}
 * @param target         {@code page=2} for a search ({@code start=10} in older runs), the posting's id
 * @param attempt        the attempt of the same request, from 1
 * @param ms             how long the attempt took, refused ones included
 * @param status         the HTTP status; {@code null} when no answer came
 * @param outcome        {@code ok}, {@code throttled}, {@code blocked}, {@code gone}, {@code unavailable} or
 *                       {@code error}
 * @param fabric         the answer's {@code x-li-fabric}; {@code null} when it had none
 * @param pop            the answer's {@code x-li-pop}; {@code null} when it had none
 * @param retryAfter     the answer's {@code Retry-After} as written; {@code null} when it had none
 * @param setCookieNames the names of the cookies the answer set, without values
 * @param search         {@code null} when the request was not a search and in a run stored before it was recorded
 * @param found          the cards on the page of search results; {@code null} when the answer was none and in a run
 *                       stored before it was recorded
 */
public record RunRequestBody(
        int n,
        @KeysOf(RequestEndpoint.class) String endpoint,
        String target,
        int attempt,
        Instant sentAt,
        long ms,
        @Nullable Integer status,
        @KeysOf(RequestOutcome.class) String outcome,
        @Nullable String fabric,
        @Nullable String pop,
        @Nullable String retryAfter,
        List<String> setCookieNames,
        @Nullable RunSearchBody search,
        @Nullable Integer found) {

    static RunRequestBody from(SourceRequest request) {
        return new RunRequestBody(
                request.n(),
                ApiKeys.of(request.endpoint()),
                request.target(),
                request.attempt(),
                request.sentAt(),
                request.ms(),
                request.status(),
                ApiKeys.of(request.outcome()),
                request.fabric(),
                request.pop(),
                request.retryAfter(),
                request.setCookieNames(),
                RunSearchBody.from(request.search()),
                request.found());
    }
}
