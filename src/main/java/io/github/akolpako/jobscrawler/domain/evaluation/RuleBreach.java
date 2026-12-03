package io.github.akolpako.jobscrawler.domain.evaluation;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A hard rule a vacancy is said to fail, with the phrase that shows it.
 *
 * @param criterion the key of the hard rule, or {@link Criteria.HardRule#COMPANY_BLOCKED}
 * @param quote     the phrase of the vacancy; {@code null} for a blocked company and for old verdicts where the agent
 *                  gave none
 */
public record RuleBreach(String criterion, @Nullable String quote) {

    public RuleBreach {
        Objects.requireNonNull(criterion, "criterion");
        if (criterion.isBlank()) {
            throw new IllegalArgumentException("A rule breach names its criterion");
        }
    }
}
