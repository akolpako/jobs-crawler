package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A hard rule to save. Fields may be {@code null} because a request may omit them.
 *
 * @param key     {@code null} for a rule saved the first time: the server makes it of the label, and it never changes
 *                after
 * @param fail    when the vacancy is filtered out; {@code null} when the rule only marks
 * @param unclear when the vacancy passes with the rule's mark; {@code null} when the rule never marks
 * @param pass    what passes, for the agent; {@code null} when the rule gives none
 * @param countries ISO codes of the countries the rule allows places in, only on a rule with {@code fail};
 *                  {@code null} when the rule names none
 */
record HardRuleRequest(
        @Nullable String key,
        @Nullable String label,
        @Nullable String fail,
        @Nullable String unclear,
        @Nullable String pass,
        @Nullable List<String> countries) {}
