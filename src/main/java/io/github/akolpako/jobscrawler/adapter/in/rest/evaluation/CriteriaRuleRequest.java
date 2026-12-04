package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import org.jspecify.annotations.Nullable;

/**
 * A plus or minus to save.
 *
 * @param weight what the rule adds to the raw score: 0 or more for a plus, 0 or less for a minus
 * @param label  a short name for the breakdown and the reject reason; {@code null} when the start of the text
 *               serves
 */
record CriteriaRuleRequest(
        @Nullable Integer n,
        @Nullable String text,
        @Nullable Integer weight,
        @Nullable String label) {}
