package io.github.akolpako.jobscrawler.adapter.in.mcp.shared;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of the MCP adapter itself: tool input it cannot hand to a use case. */
public enum McpRefusal implements MessageKey {
    LIMIT,
    NOT_FOUND_ALONE,
    BRIEF_LANGUAGE,
    ISO_DATE,
    RED_FLAG_MONTH,
    OTHER_MARK,
    VACANCY_PREFIX,
    EMPTY_RULE,
    ONE_PLACE_ANSWER,
    VERDICT_WITHOUT_VACANCY,
    SUMMARY_NEEDED,
    SUMMARY_FILLER,
    SUMMARY_LANGUAGE,
    PLUS_AND_MINUS_NEEDED,
    RATING_FAULT,
    RATING_FAULTS,
    NUMBERED_FAULT,
    FAULT_LIST,
    REJECT_INCOMPLETE,
    RULE_CRITERION,
    PROPOSAL_FIELD,
    UNKNOWN_DECISION,
    UNKNOWN_KEY,
    ISO_INSTANT,
    REJECTION_NEEDS_REASON,
    STATUS;

    @Override
    public String key() {
        return "mcp." + name().toLowerCase(Locale.ROOT);
    }
}
