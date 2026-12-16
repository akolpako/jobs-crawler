package io.github.akolpako.jobscrawler.application.port.out.collect;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What the record of a run keeps of one answer of a site, without its body and without cookie values.
 *
 * @param fabric         the {@code x-li-fabric} header; {@code null} when the answer had none
 * @param pop            the {@code x-li-pop} header; {@code null} when the answer had none
 * @param retryAfter     the {@code Retry-After} header as the site wrote it; {@code null} when the answer had none
 * @param setCookieNames the names of the cookies the answer set; empty for a source that takes no cookies
 */
public record SiteAnswer(
        int status,
        @Nullable String fabric,
        @Nullable String pop,
        @Nullable String retryAfter,
        List<String> setCookieNames) {

    public SiteAnswer {
        setCookieNames = List.copyOf(Objects.requireNonNull(setCookieNames, "setCookieNames"));
    }

    /** @param retryAfter the {@code Retry-After} header; {@code null} when the answer had none */
    public static SiteAnswer of(int status, @Nullable String retryAfter) {
        return new SiteAnswer(status, null, null, retryAfter, List.of());
    }
}
