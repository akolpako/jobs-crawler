package io.github.akolpako.jobscrawler.domain.proposal;

/** The list of rules a change is made to: one of the criteria or a word list of the title rules in the settings. */
public enum RuleTarget {
    HARD_RULE,
    PLUS,
    MINUS,
    TITLE_PASS,
    TITLE_FAIL,
    TITLE_OVERRIDE;

    /** Whether the change goes to the title rules of the settings rather than to the criteria. */
    public boolean titleRule() {
        return this == TITLE_PASS || this == TITLE_FAIL || this == TITLE_OVERRIDE;
    }
}
