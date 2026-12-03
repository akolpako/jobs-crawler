package io.github.akolpako.jobscrawler.domain.place;

import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.Instant;
import java.util.Objects;

/**
 * A spelling handed to one batch of the filter agent, which marks it. A lease that ran out is not cleared: the
 * spelling is simply free again.
 *
 * @param batchId the batch the spelling went to
 * @param until   after this moment the spelling is free and an answer of the batch is refused
 */
public record SpellingLease(String batchId, Instant until) {

    public SpellingLease {
        Texts.requireNonBlank(batchId, "batchId");
        Objects.requireNonNull(until, "until");
    }

    public boolean unexpired(Instant now) {
        return now.isBefore(until);
    }
}
