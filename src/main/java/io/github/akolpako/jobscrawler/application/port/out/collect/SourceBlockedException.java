package io.github.akolpako.jobscrawler.application.port.out.collect;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The source refuses automated access: rate limit, captcha or a redirect to a login page. The source is not
 * asked again until the cooldown after the block ends; working around the block is not allowed.
 */
public class SourceBlockedException extends SourceException {

    private final @Nullable Instant retryAfter;
    private final List<String> headers;

    public SourceBlockedException(String message) {
        this(message, null);
    }

    /** @param retryAfter the moment the answer's {@code Retry-After} named; {@code null} when it named none */
    public SourceBlockedException(String message, @Nullable Instant retryAfter) {
        this(message, retryAfter, List.of());
    }

    /**
     * @param retryAfter the moment the answer's {@code Retry-After} named; {@code null} when it named none
     * @param headers    the names of the refusing answer's headers, without values; empty when not known
     */
    public SourceBlockedException(String message, @Nullable Instant retryAfter, List<String> headers) {
        super(message);
        this.retryAfter = retryAfter;
        this.headers = List.copyOf(Objects.requireNonNull(headers, "headers"));
    }

    /** {@code null} when the answer had no readable {@code Retry-After}. */
    public @Nullable Instant retryAfter() {
        return retryAfter;
    }

    /** The names of the refusing answer's headers; empty when the source did not give them. */
    public List<String> headers() {
        return headers;
    }
}
