package io.github.akolpako.jobscrawler.domain.proposal;

import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The user's answer to a proposal.
 *
 * @param reason the user's words as said; {@code null} when the user gave none
 */
public record Decision(
        Instant at, DecisionChannel via, @Nullable String reason) {

    public Decision {
        Objects.requireNonNull(at, "at");
        Objects.requireNonNull(via, "via");
        reason = Texts.blankToNull(reason);
    }
}
