package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpRefusal;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A verdict of the filter agent.
 *
 * @param role      the vacancy's role, so that a verdict under the wrong id is refused
 * @param verdict   pass or reject
 * @param rules     every hard rule a rejection fails, each with its own quote; leave out for a pass
 * @param marks     keys of hard rules the text leaves unclear about
 * @param other     the agent's words for an unclear point no hard rule fits
 */
record FilterInput(
        @JsonPropertyDescription("A vacancy of the batch") String vacancyId,

        @JsonPropertyDescription("The role of this vacancy, copied from the batch, so the server can check the "
                + "verdict belongs to it")
        String role,

        @JsonPropertyDescription("pass or reject") String verdict,

        @JsonPropertyDescription("For a rejection: every hard rule whose fail the vacancy plainly shows, each "
                + "once, each with its own quote; leave out for a pass")
        @Nullable
        List<@Nullable RuleInput> rules,

        @JsonPropertyDescription("Keys of hard rules whose unclear fits the vacancy") @Nullable
        List<String> marks,

        @JsonPropertyDescription("Only when the text leaves something unclear that no hard rule covers: what, in "
                + "your own words, at most 30 characters")
        @Nullable
        String other) {

    FilterSubmission toSubmission() {
        String id = givenVacancyId();
        try {
            return new FilterSubmission(
                    id,
                    givenRole(),
                    new FilterVerdict(
                            McpKeys.parse(Verdict.class, Objects.requireNonNull(verdict, "verdict"), "verdict"),
                            breaches(),
                            AgentMarks.of(marks, other)));
        } catch (InvalidValueException e) {
            throw new InvalidValueException(McpRefusal.VACANCY_PREFIX.with(id, e.message()), e);
        }
    }

    /** A verdict without an id cannot be matched to a vacancy; the agent learns it as a refusal. */
    @SuppressWarnings("ConstantConditions")
    private String givenVacancyId() {
        String given = vacancyId;
        if (given == null) {
            throw new InvalidValueException(McpRefusal.VERDICT_WITHOUT_VACANCY.with());
        }
        return given;
    }

    /** A role the schema check let through as {@code null} is handed on empty, which the server refuses. */
    @SuppressWarnings("ConstantConditions")
    private String givenRole() {
        String given = role;
        return given == null ? "" : given;
    }

    private List<RuleBreach> breaches() {
        List<@Nullable RuleInput> given = rules;
        if (given == null) {
            return List.of();
        }
        return given.stream().map(FilterInput::breach).toList();
    }

    private static RuleBreach breach(@Nullable RuleInput rule) {
        if (rule == null) {
            throw new InvalidValueException(McpRefusal.EMPTY_RULE.with());
        }
        return rule.toDomain();
    }
}
