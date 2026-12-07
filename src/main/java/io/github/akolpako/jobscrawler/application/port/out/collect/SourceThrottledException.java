package io.github.akolpako.jobscrawler.application.port.out.collect;

import java.util.List;
import java.util.Objects;

/**
 * The site showed a check instead of the answer, one it shows to a share of requests: the same request is worth
 * repeating after a wait. Solving the check is not allowed; a repeat goes out as the first attempt did.
 */
public class SourceThrottledException extends SourceException {

    private final List<String> headers;

    /** @param headers the names of the refusing answer's headers, without values */
    public SourceThrottledException(String message, List<String> headers) {
        super(message);
        this.headers = List.copyOf(Objects.requireNonNull(headers, "headers"));
    }

    /** The names of the refusing answer's headers. */
    public List<String> headers() {
        return headers;
    }
}
