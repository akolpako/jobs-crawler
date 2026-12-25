package io.github.akolpako.jobscrawler.adapter.out.model.http;

import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * How long a caller waits for a call with its retries.
 *
 * @param deadline {@code null} when each attempt has the usual time
 */
public record Patience(CallCancel cancel, @Nullable Instant deadline) {

    static final Patience USUAL = new Patience(CallCancel.NEVER, null);

    boolean endsWithin(Duration wait, Instant now) {
        return deadline != null && !now.plus(wait).isBefore(deadline);
    }
}
