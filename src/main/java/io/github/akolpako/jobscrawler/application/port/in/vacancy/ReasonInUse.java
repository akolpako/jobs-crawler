package io.github.akolpako.jobscrawler.application.port.in.vacancy;

import io.github.akolpako.jobscrawler.domain.evaluation.RejectReason;
import java.util.Objects;

/**
 * A reason to reject a vacancy with how often the user picked it lately.
 *
 * @param recent vacancies rejected for it in the last 30 days that are still rejected
 */
public record ReasonInUse(RejectReason reason, int recent) {

    public ReasonInUse {
        Objects.requireNonNull(reason, "reason");
        if (recent < 0) {
            throw new IllegalArgumentException("recent must not be negative");
        }
    }
}
