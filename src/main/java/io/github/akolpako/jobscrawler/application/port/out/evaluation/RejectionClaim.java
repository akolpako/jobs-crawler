package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import java.util.Objects;

/**
 * One rule a filter answer says a vacancy breaks, to be checked before the rejection is stored.
 *
 * @param id    names the claim within its call
 * @param rule  a rule that rejects, so it has {@code fail}
 * @param quote the words of the vacancy the filter rests the rejection on
 */
public record RejectionClaim(String id, String vacancyId, Criteria.HardRule rule, String quote) {

    public RejectionClaim {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(vacancyId, "vacancyId");
        Objects.requireNonNull(quote, "quote");
        if (!rule.rejects()) {
            throw new IllegalArgumentException("The rule " + rule.key() + " rejects nothing");
        }
    }
}
