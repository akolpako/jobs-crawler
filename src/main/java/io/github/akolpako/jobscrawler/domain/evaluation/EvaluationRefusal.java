package io.github.akolpako.jobscrawler.domain.evaluation;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of the criteria and of the agent's verdicts. */
public enum EvaluationRefusal implements MessageKey {
    NEGATIVE_PLUS,
    POSITIVE_MINUS,
    NO_WEIGHT,
    QUOTE_OF_UNMARKED_MINUS,
    MINUS_QUOTED_TWICE,
    FOUND_OF_UNMARKED_PLUS,
    FOUND_OF_UNMARKED_MINUS,
    PLUS_FOUND_TWICE,
    MINUS_FOUND_TWICE,
    FOUND_TOO_LONG,
    FOUND_BLANK,
    RULE_FOUND_BLANK,
    UNKNOWN_MARKS,
    UNKNOWN_REJECTING_RULE,
    DUPLICATE_HARD_RULE,
    DUPLICATE_PLUS,
    DUPLICATE_MINUS,
    UNKNOWN_PLUS_NUMBERS,
    UNKNOWN_MINUS_NUMBERS,
    KEY_FORMAT,
    KEY_RESERVED,
    RULE_WITHOUT_OUTCOME,
    COUNTRY_NOT_ISO,
    COUNTRIES_WITHOUT_FAIL,
    OTHER_WITHOUT_TEXT,
    TEXT_NOT_OTHER,
    OTHER_TEXT_TOO_LONG,
    RULE_NUMBER,
    REJECT_WITHOUT_RULES,
    PASS_WITH_RULES,
    RULE_WITHOUT_QUOTE,
    RULE_NAMED_TWICE,
    RATING_OR_REJECTION;

    @Override
    public String key() {
        return "evaluation." + name().toLowerCase(Locale.ROOT);
    }
}
