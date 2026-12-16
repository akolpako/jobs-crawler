package io.github.akolpako.jobscrawler.domain.run;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * One attempt of a request a collection run sent to a site, to tell later how often and how soon the site refuses.
 * Holds no cookie value.
 *
 * @param n              the number of the attempt in the run, repeats included, counted from 1
 * @param target         what the request named: {@code page=2} for a search ({@code start=10} in older runs), the posting's id
 * @param attempt        the attempt of the same request, counted from 1
 * @param ms             how long the attempt took until its answer was read, refused ones included
 * @param status         the HTTP status; {@code null} when no answer came
 * @param fabric         the site's {@code x-li-fabric} header; {@code null} when the answer had none
 * @param pop            the site's {@code x-li-pop} header; {@code null} when the answer had none
 * @param retryAfter     the {@code Retry-After} header as the site wrote it; {@code null} when the answer had none
 * @param setCookieNames the names of the cookies the answer set, without their values
 * @param search         {@code null} when the request was not a search and in a run stored before it was recorded
 * @param found          the cards on the page of search results; {@code null} when the answer was none and in a run
 *                       stored before it was recorded
 */
public record SourceRequest(
        int n,
        RequestEndpoint endpoint,
        String target,
        int attempt,
        Instant sentAt,
        long ms,
        @Nullable Integer status,
        RequestOutcome outcome,
        @Nullable String fabric,
        @Nullable String pop,
        @Nullable String retryAfter,
        List<String> setCookieNames,
        @Nullable RequestSearch search,
        @Nullable Integer found) {

    public SourceRequest {
        if (n < 1) {
            throw new IllegalArgumentException("n must be positive: " + n);
        }
        if (attempt < 1) {
            throw new IllegalArgumentException("attempt must be positive: " + attempt);
        }
        if (ms < 0) {
            throw new IllegalArgumentException("ms must not be negative: " + ms);
        }
        if (found != null && found < 0) {
            throw new IllegalArgumentException("found must not be negative: " + found);
        }
        Objects.requireNonNull(endpoint, "endpoint");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(sentAt, "sentAt");
        Objects.requireNonNull(outcome, "outcome");
        setCookieNames = List.copyOf(Objects.requireNonNull(setCookieNames, "setCookieNames"));
    }
}
