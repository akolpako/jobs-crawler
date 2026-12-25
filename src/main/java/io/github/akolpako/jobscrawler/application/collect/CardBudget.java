package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.model.TaskEstimates;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardCall;
import io.github.akolpako.jobscrawler.domain.run.CardCheckOutcome;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * What the card check of one collect run may spend. The limits are checked before each call: a call already sent
 * may take the step past the limit of cost, while it gets only the time that is left. The cost of a model without a
 * known price is not known either, so only the limits of cards and time hold then.
 */
final class CardBudget {

    static final int MAX_CARDS = 200;
    static final Duration MAX_TIME = Duration.ofSeconds(60);

    private final Instant deadline;
    private int cards;
    private BigDecimal costUsd = BigDecimal.ZERO;

    CardBudget(Instant start) {
        this.deadline = start.plus(MAX_TIME);
    }

    /** The limit that holds off the next call, empty when the budget allows one. */
    Optional<CardCheckOutcome> reached(Instant now) {
        if (cards >= MAX_CARDS) {
            return Optional.of(CardCheckOutcome.LIMIT_CARDS);
        }
        if (costUsd.compareTo(TaskEstimates.CARD_CHECK_STOPS_AT_USD) >= 0) {
            return Optional.of(CardCheckOutcome.LIMIT_COST);
        }
        if (!now.isBefore(deadline)) {
            return Optional.of(CardCheckOutcome.LIMIT_TIME);
        }
        return Optional.empty();
    }

    /** The time the next call may take; not positive when none is left. */
    Duration left(Instant now) {
        return Duration.between(now, deadline);
    }

    /** How many of {@code waiting} cards the next call takes. */
    int nextBatch(int waiting) {
        return Math.min(Math.min(CardCall.MAX_CARDS, MAX_CARDS - cards), waiting);
    }

    void sent(int batch) {
        cards += batch;
    }

    void spent(BigDecimal callCostUsd) {
        costUsd = costUsd.add(callCostUsd);
    }
}
