package io.github.akolpako.jobscrawler.adapter.in.rest.duplicate;

import org.jspecify.annotations.Nullable;

/**
 * A row of the duplicates: a pair by its latest decision.
 *
 * @param decision the latest entry of the journal on the pair
 * @param checked  the latest entry of the server on the pair, with its signals; the same as {@code decision} when the
 *                 server decided last, {@code null} when only the user decided
 * @param vacancy  the vacancy decided on; {@code null} when it is no longer stored
 * @param other    the other vacancy; {@code null} when it is no longer stored
 */
record DuplicatePairBody(
        DecisionBody decision,
        @Nullable DecisionBody checked,
        @Nullable DuplicateVacancyBody vacancy,
        @Nullable DuplicateVacancyBody other) {}
