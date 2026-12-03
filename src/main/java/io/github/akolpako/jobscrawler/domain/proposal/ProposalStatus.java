package io.github.akolpako.jobscrawler.domain.proposal;

public enum ProposalStatus {
    PENDING,
    ACCEPTED,
    REJECTED,
    /** Accepted after the rule it changes had changed: nothing was applied. */
    OUTDATED
}
